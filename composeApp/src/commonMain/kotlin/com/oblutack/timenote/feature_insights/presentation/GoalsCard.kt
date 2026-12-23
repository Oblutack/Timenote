package com.oblutack.timenote.feature_insights.presentation

import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_insights.domain.GOAL_MIN_MINUTES
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import com.oblutack.timenote.feature_insights.domain.GoalProgress
import com.oblutack.timenote.feature_insights.domain.goalAmount
import com.oblutack.timenote.feature_insights.domain.goalLabel
import com.oblutack.timenote.feature_insights.domain.goalMaxMinutes
import com.oblutack.timenote.feature_insights.domain.goalProgress
import com.oblutack.timenote.feature_insights.domain.goalsForWork
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val MAX_GOALS = 8

private fun nameResolver(folders: List<ProjectFolder>, tags: List<TimenoteFolder>): (GoalKind, String) -> String? = { kind, id ->
    when (kind) {
        GoalKind.FOLDER -> folders.firstOrNull { it.id == id && !it.isDeleted }?.name
        GoalKind.TAG -> tags.firstOrNull { it.id == id }?.name
        GoalKind.ALL -> null
    }
}

/** A thin bar that fills with the progress of a goal; green once it is reached. */
@Composable
private fun GoalBar(progress: GoalProgress) {
    val color = if (progress.reached) TnTheme.colors.success else DefaultAccentColor
    Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(TnShape.Pill).background(TnTheme.colors.surfaceRaised)) {
        if (progress.fraction > 0f) Box(modifier = Modifier.fillMaxWidth(progress.fraction).height(6.dp).clip(TnShape.Pill).background(color))
    }
}

/** The goals with their progress today or this week, and a way to add or change one. */
@Composable
fun GoalsCard(
    goals: List<Goal>,
    sessions: List<Timenote>,
    folders: List<ProjectFolder>,
    tags: List<TimenoteFolder>,
    today: LocalDate,
    zone: TimeZone,
    onSave: (Goal) -> Unit,
    onDelete: (String) -> Unit
) {
    var editing by remember { mutableStateOf<Goal?>(null) }
    var adding by remember { mutableStateOf(false) }
    val nameOf = remember(folders, tags) { nameResolver(folders, tags) }
    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) {
        Text("GOALS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(12.dp))
        if (goals.isEmpty()) {
            Text("Set a time to aim for each day or week, for all your work, a folder or a tag.", color = TextSecondary, fontSize = TnType.Body)
        }
        goals.forEach { goal ->
            val progress = goalProgress(goal, sessions, today, zone)
            Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Small).clickable(role = Role.Button) { editing = goal }.padding(vertical = 8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(goalLabel(goal, nameOf), color = TextPrimary, fontSize = TnType.Body, modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Text(
                        if (progress.reached) "Reached" else "${goalAmount((progress.doneSeconds / 60))} of ${goalAmount(goal.targetMinutes)}",
                        color = if (progress.reached) TnTheme.colors.success else TextSecondary,
                        fontSize = TnType.Caption
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                GoalBar(progress)
            }
        }
        if (goals.size < MAX_GOALS) {
            TextButton(onClick = { adding = true }) { Text("+ Add a goal", color = DefaultAccentColor) }
        }
    }
    if (adding || editing != null) {
        GoalEditorSheet(
            existing = editing,
            folders = folders.filter { !it.isDeleted },
            tags = tags,
            onDismiss = { adding = false; editing = null },
            onSave = { onSave(it); adding = false; editing = null },
            onDelete = { id -> onDelete(id); adding = false; editing = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalEditorSheet(
    existing: Goal?,
    folders: List<ProjectFolder>,
    tags: List<TimenoteFolder>,
    onDismiss: () -> Unit,
    onSave: (Goal) -> Unit,
    onDelete: (String) -> Unit
) {
    var kind by remember { mutableStateOf(existing?.kind ?: GoalKind.ALL) }
    var targetId by remember { mutableStateOf(existing?.targetId) }
    var period by remember { mutableStateOf(existing?.period ?: GoalPeriod.DAILY) }
    var minutes by remember { mutableStateOf(existing?.targetMinutes ?: 120) }
    fun step(m: Int) = if (m <= 30) 5 else 15
    val canSave = kind == GoalKind.ALL || targetId != null

    ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text(if (existing == null) "New goal" else "Change goal", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))

            Text("COUNTS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(GoalKind.ALL to "All work", GoalKind.FOLDER to "A folder", GoalKind.TAG to "A tag").forEach { (k, label) ->
                    GoalChip(label, kind == k) { if (kind != k) { kind = k; targetId = null } }
                }
            }
            if (kind != GoalKind.ALL) {
                Spacer(modifier = Modifier.height(12.dp))
                val options: List<Pair<String, String>> =
                    if (kind == GoalKind.FOLDER) folders.map { it.id to it.name } else tags.map { it.id to it.name }
                if (options.isEmpty()) {
                    Text(if (kind == GoalKind.FOLDER) "No folders yet." else "No tags yet.", color = TextSecondary, fontSize = TnType.Body)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (id, name) -> GoalChip(name, targetId == id) { targetId = id } }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text("HOW OFTEN", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoalChip("Each day", period == GoalPeriod.DAILY) { period = GoalPeriod.DAILY; minutes = minutes.coerceAtMost(goalMaxMinutes(period)) }
                GoalChip("Each week", period == GoalPeriod.WEEKLY) { period = GoalPeriod.WEEKLY }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text("AMOUNT", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoalChip("\u2212", false) { minutes = (minutes - step(minutes - 1)).coerceAtLeast(GOAL_MIN_MINUTES) }
                Text(goalAmount(minutes), color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.width(150.dp).padding(horizontal = 16.dp))
                GoalChip("+", false) { minutes = (minutes + step(minutes)).coerceAtMost(goalMaxMinutes(period)) }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { onSave(Goal(existing?.id ?: newId(), kind, if (kind == GoalKind.ALL) null else targetId, period, minutes, existing?.createdAt ?: getCurrentTimeMillis())) },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Save") }
            if (existing != null) {
                TextButton(onClick = { onDelete(existing.id) }, modifier = Modifier.fillMaxWidth()) { Text("Delete this goal", color = TnTheme.colors.danger) }
            }
        }
    }
}

@Composable
private fun GoalChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(TnShape.Pill)
            .semantics { this.selected = selected }
            .background(if (selected) DefaultAccentColor else TnTheme.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) TnTheme.colors.onAccent else TextPrimary, fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * On the timer: one thin line per goal the work in hand counts for (at most two), with the running session included.
 * Nothing is shown when no goal applies.
 */
@Composable
fun TimerGoalLines(folderId: String?, tagIds: List<String>, runningSeconds: Int) {
    val container = LocalAppContainer.current
    val goals by container.goalRepository.goals.collectAsState(emptyList())
    val sessions by container.sessionRepository.timenotes.collectAsState()
    val zone = TimeZone.currentSystemDefault()
    val today = Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(zone).date
    val relevant = goalsForWork(goals, folderId, tagIds).take(2)
    if (relevant.isEmpty()) return
    val folders by container.sessionRepository.folders.collectAsState()
    val tags by container.sessionRepository.tags.collectAsState()
    val nameOf = remember(folders, tags) { nameResolver(folders, tags) }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 24.dp, end = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        relevant.forEach { goal ->
            val progress = goalProgress(goal, sessions, today, zone, extraSeconds = runningSeconds)
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(goalLabel(goal, nameOf), color = TextSecondary, fontSize = TnType.Caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Text(
                        if (progress.reached) "Reached" else "${goalAmount(progress.doneSeconds / 60)} of ${goalAmount(goal.targetMinutes)}",
                        color = if (progress.reached) TnTheme.colors.success else TextSecondary, fontSize = TnType.Caption
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                GoalBar(progress)
            }
        }
    }
}

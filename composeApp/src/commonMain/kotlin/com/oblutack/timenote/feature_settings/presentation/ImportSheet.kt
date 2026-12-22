package com.oblutack.timenote.feature_settings.presentation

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
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.LocalFileOpener
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.cardDuration
import com.oblutack.timenote.feature_settings.domain.DateOrder
import com.oblutack.timenote.feature_settings.domain.ProjectMapping
import com.oblutack.timenote.feature_settings.domain.parseSessionsCsv
import com.oblutack.timenote.feature_settings.domain.planImport
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TagColorChoices
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Settings > Import sessions: a CSV file from Toggl, Clockify or Timenote is read, shown as a preview, and its sessions are added.
 * Nothing existing is changed and a session that is already here is skipped, so the same file can be imported twice.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportSheet(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val repository = container.sessionRepository
    val sessions by repository.timenotes.collectAsState()
    val folders by repository.folders.collectAsState()
    val tags by repository.tags.collectAsState()
    val opener = LocalFileOpener.current
    val zone = TimeZone.currentSystemDefault()

    var fileText by remember { mutableStateOf<String?>(null) }
    var unreadable by remember { mutableStateOf(false) }
    var order by remember { mutableStateOf<DateOrder?>(null) }
    var mapping by remember { mutableStateOf(ProjectMapping.FOLDERS) }
    var importTags by remember { mutableStateOf(true) }
    var added by remember { mutableStateOf<Int?>(null) }

    val parse = remember(fileText, order) { fileText?.let { parseSessionsCsv(it, zone, order) } }
    val plan = remember(parse, mapping, importTags, sessions, folders, tags) {
        parse?.takeIf { it.problem == null }?.let {
            planImport(it.sessions, mapping, importTags, folders, tags, sessions, getCurrentTimeMillis(), TagColorChoices, ::newId)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Import sessions", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("From a CSV file of Toggl or Clockify (the detailed report) or a Timenote export. Nothing you have is changed; sessions already here are skipped.", color = TextSecondary, fontSize = TnType.Caption)

            val done = added
            when {
                done != null -> {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(if (done == 0) "Nothing new to add." else "Added $done ${if (done == 1) "session" else "sessions"}.", color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(24.dp))
                    ImportButton("Done", onClick = onDismiss)
                }
                parse == null || parse.problem != null -> {
                    if (unreadable || parse?.problem != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(parse?.problem ?: "That file could not be read.", color = TnTheme.colors.danger, fontSize = TnType.Body)
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    ImportButton("Choose a CSV file") {
                        opener.openText { text ->
                            unreadable = text == null
                            fileText = text
                            order = null
                        }
                    }
                }
                else -> {
                    val sessionsFound = parse.sessions
                    val first = sessionsFound.minOf { it.startMillis }
                    val last = sessionsFound.maxOf { it.endMillis }
                    fun day(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date.toString()
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        "${sessionsFound.size} ${if (sessionsFound.size == 1) "session" else "sessions"} from ${parse.source?.label}",
                        color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${day(first)} to ${day(last)} \u00B7 ${cardDuration(sessionsFound.sumOf { it.activeSeconds })} of work", color = TextSecondary, fontSize = TnType.Body)
                    if (parse.skippedRows > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${parse.skippedRows} ${if (parse.skippedRows == 1) "row" else "rows"} could not be read and will be left out.", color = TnTheme.colors.pause, fontSize = TnType.Body)
                    }
                    if (plan != null && plan.alreadyThere > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${plan.alreadyThere} ${if (plan.alreadyThere == 1) "is" else "are"} already in Timenote and will be skipped.", color = TextSecondary, fontSize = TnType.Body)
                    }

                    if (parse.dateOrderIsGuess || order != null) {
                        ImportLabel("DATES ARE WRITTEN")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(DateOrder.MDY, DateOrder.DMY).forEach { o -> ImportChip(o.label + if (o == DateOrder.MDY) " (03/04 is 4 March)" else " (03/04 is 3 April)", parse.dateOrder == o) { order = o } }
                        }
                    }

                    val projects = sessionsFound.map { it.project }.filter { it.isNotBlank() }.distinct()
                    if (projects.isNotEmpty()) {
                        ImportLabel("PROJECTS (${projects.size}) BECOME")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProjectMapping.entries.forEach { m -> ImportChip(m.label, mapping == m) { mapping = m } }
                        }
                    }
                    if (sessionsFound.any { it.tags.isNotEmpty() }) {
                        ImportLabel("TAGS")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ImportChip("Keep them", importTags) { importTags = true }
                            ImportChip("Leave them out", !importTags) { importTags = false }
                        }
                    }
                    if (plan != null && (plan.newFolders.isNotEmpty() || plan.newTags.isNotEmpty())) {
                        Spacer(modifier = Modifier.height(16.dp))
                        val made = buildList {
                            if (plan.newFolders.isNotEmpty()) add("${plan.newFolders.size} new ${if (plan.newFolders.size == 1) "folder" else "folders"}")
                            if (plan.newTags.isNotEmpty()) add("${plan.newTags.size} new ${if (plan.newTags.size == 1) "tag" else "tags"}")
                        }
                        Text("Makes ${made.joinToString(" and ")}; ones you already have are reused.", color = TextSecondary, fontSize = TnType.Caption)
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    val count = plan?.sessions?.size ?: 0
                    ImportButton(if (count == 0) "Nothing new to add" else "Add $count ${if (count == 1) "session" else "sessions"}", enabled = count > 0) {
                        plan?.let {
                            repository.importSessions(it.newFolders, it.newTags, it.sessions)
                            added = it.sessions.size
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ImportButton("Choose another file", primary = false) { fileText = null; order = null }
                }
            }
        }
    }
}

@Composable
private fun ImportButton(label: String, enabled: Boolean = true, primary: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) TnTheme.colors.accent else TnTheme.colors.surfaceRaised,
            contentColor = if (primary) TnTheme.colors.onAccent else TextPrimary,
            disabledContainerColor = TnTheme.colors.surfaceRaised,
            disabledContentColor = TextSecondary
        )
    ) { Text(label) }
}

@Composable
private fun ImportLabel(text: String) {
    Spacer(modifier = Modifier.height(20.dp))
    Text(text, color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun ImportChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(TnShape.Pill)
            .semantics { this.selected = selected }
            .background(if (selected) DefaultAccentColor else TnTheme.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) TnTheme.colors.onAccent else TextPrimary, fontSize = TnType.Body)
    }
}

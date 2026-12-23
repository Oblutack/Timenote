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
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.LocalFileSaver
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.feature_history.domain.ExportFormat
import com.oblutack.timenote.feature_history.domain.ExportRange
import com.oblutack.timenote.feature_history.domain.ExportScope
import com.oblutack.timenote.feature_history.domain.exportFileName
import com.oblutack.timenote.feature_history.domain.sessionsAsCsv
import com.oblutack.timenote.feature_history.domain.sessionsAsMarkdown
import com.oblutack.timenote.feature_history.domain.sessionsToExport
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

private enum class ScopeKind { ALL, FOLDER, TAG }

/** Settings > Export sessions: all of them, one folder or one tag, in a time range, as a CSV or Markdown file saved where the person picks. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportSheet(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val sessions by container.sessionRepository.timenotes.collectAsState()
    val folders by container.sessionRepository.folders.collectAsState()
    val tags by container.sessionRepository.tags.collectAsState()
    val saver = LocalFileSaver.current
    val zone = TimeZone.currentSystemDefault()
    val now = getCurrentTimeMillis()
    val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date

    var kind by remember { mutableStateOf(ScopeKind.ALL) }
    var targetId by remember { mutableStateOf<String?>(null) }
    var range by remember { mutableStateOf(ExportRange.ALL) }
    var format by remember { mutableStateOf(ExportFormat.CSV) }

    val scope = when (kind) {
        ScopeKind.ALL -> ExportScope()
        ScopeKind.FOLDER -> ExportScope(folderId = targetId)
        ScopeKind.TAG -> ExportScope(tagId = targetId)
    }
    val needsTarget = kind != ScopeKind.ALL && targetId == null
    val chosen = remember(sessions, scope, range, today) { sessionsToExport(sessions, scope, range, today, zone) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Export sessions", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("Saves a file where you choose. Nothing is uploaded.", color = TextSecondary, fontSize = TnType.Caption)

            ExportLabel("WHICH SESSIONS")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportChip("All", kind == ScopeKind.ALL) { kind = ScopeKind.ALL; targetId = null }
                ExportChip("A folder", kind == ScopeKind.FOLDER) { if (kind != ScopeKind.FOLDER) { kind = ScopeKind.FOLDER; targetId = null } }
                ExportChip("A tag", kind == ScopeKind.TAG) { if (kind != ScopeKind.TAG) { kind = ScopeKind.TAG; targetId = null } }
            }
            if (kind != ScopeKind.ALL) {
                Spacer(modifier = Modifier.height(12.dp))
                val options = if (kind == ScopeKind.FOLDER) folders.filter { !it.isDeleted }.map { it.id to it.name } else tags.map { it.id to it.name }
                if (options.isEmpty()) Text(if (kind == ScopeKind.FOLDER) "No folders yet." else "No tags yet.", color = TextSecondary, fontSize = TnType.Body)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (id, name) -> ExportChip(name, targetId == id) { targetId = id } }
                }
            }

            ExportLabel("WHEN")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportRange.entries.forEach { r -> ExportChip(r.label, range == r) { range = r } }
            }

            ExportLabel("FILE")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormat.entries.forEach { f -> ExportChip(f.label, format == f) { format = f } }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    val names = folders.associate { it.id to it.name }
                    val text = when (format) {
                        ExportFormat.CSV -> sessionsAsCsv(chosen, names, zone)
                        ExportFormat.MARKDOWN -> sessionsAsMarkdown(chosen, names, zone, today.year)
                    }
                    saver.save(exportFileName(today, format), format.mimeType, text)
                    onDismiss()
                },
                enabled = chosen.isNotEmpty() && !needsTarget,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) {
                Text(if (needsTarget) "Choose one above" else if (chosen.isEmpty()) "No sessions match" else "Export ${chosen.size} ${if (chosen.size == 1) "session" else "sessions"}")
            }
        }
    }
}

@Composable
private fun ExportLabel(text: String) {
    Spacer(modifier = Modifier.height(20.dp))
    Text(text, color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun ExportChip(label: String, selected: Boolean, onClick: () -> Unit) {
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

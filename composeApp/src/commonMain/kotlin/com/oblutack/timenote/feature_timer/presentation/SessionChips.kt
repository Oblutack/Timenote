package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.ui.components.TnDropdownMenu
import com.oblutack.timenote.ui.components.TnMenuItem
import com.oblutack.timenote.ui.components.TnMenuTone
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.oblutack.timenote.feature_history.domain.identityColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/** How many tag chips fit in the line before the rest are counted ("+2"). */
const val SESSION_CHIPS_MAX_TAGS = 3

/**
 * What the chip line says about the tags: the names of the first few selected tags, then how many more.
 * Pure so it can be tested; the colours are looked up by the caller.
 */
fun visibleTagChips(selectedCount: Int): Pair<Int, Int> {
    val shown = minOf(selectedCount, SESSION_CHIPS_MAX_TAGS)
    return shown to (selectedCount - shown)
}

/**
 * The folder and tags of the session, in one line above the controls: a folder chip (tap to choose), the selected tags,
 * and a chip that opens the full tag list. While idle they come filled in from the last session.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionChips(state: TimerState, onAction: (TimerAction) -> Unit) {
    var folderMenuOpen by remember { mutableStateOf(false) }
    val folder = state.selectedFolder
    val (shown, hidden) = visibleTagChips(state.selectedCategories.size)

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // The folder
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(TnShape.Pill)
                    .background(if (folder != null) folder.color.copy(alpha = 0.2f) else Color.Transparent)
                    .border(1.dp, folder?.color ?: TextSecondary.copy(alpha = 0.5f), TnShape.Pill)
                    .clickable(role = Role.Button) { folderMenuOpen = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                if (folder != null) {
                    Box(modifier = Modifier.size(8.dp).background(folder.color, CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = folder?.name ?: "No folder",
                    color = if (folder != null) TextPrimary else TextSecondary,
                    fontSize = TnType.Caption,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            TnDropdownMenu(expanded = folderMenuOpen, onDismissRequest = { folderMenuOpen = false }) {
                TnMenuItem(
                    "No folder",
                    tone = TnMenuTone.Quiet,
                    selected = state.selectedFolder == null,
                    onClick = { onAction(TimerAction.SelectFolder(null)); folderMenuOpen = false }
                )
                state.availableFolders.forEach { f ->
                    TnMenuItem(
                        f.name,
                        dotColor = f.color,
                        selected = state.selectedFolder?.id == f.id,
                        onClick = {
                            // the action toggles when the same folder is tapped again; "pick" must not clear it
                            if (state.selectedFolder?.id != f.id) onAction(TimerAction.SelectFolder(f))
                            folderMenuOpen = false
                        }
                    )
                }
            }
        }

        // The selected tags (tapping one opens the full list)
        state.selectedCategories.take(shown).forEach { tag ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(TnShape.Pill)
                    .background(tag.color.copy(alpha = 0.2f))
                    .border(1.dp, tag.color, TnShape.Pill)
                    .clickable(role = Role.Button) { onAction(TimerAction.ToggleTagsRowVisibility) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).background(tag.color, CircleShape))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tag.name, color = TextPrimary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        if (hidden > 0) {
            Text(
                text = "+$hidden",
                color = TextSecondary,
                fontSize = TnType.Caption,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterVertically).clickable(role = Role.Button) { onAction(TimerAction.ToggleTagsRowVisibility) }.padding(4.dp)
            )
        }

        // Opens and closes the full tag list
        Box(
            modifier = Modifier
                .clip(TnShape.Pill)
                .background(if (state.selectedCategories.isNotEmpty()) TnTheme.colors.surface else Color.Transparent)
                .border(1.dp, TextSecondary.copy(alpha = 0.5f), TnShape.Pill)
                .clickable(role = Role.Button) { onAction(TimerAction.ToggleTagsRowVisibility) }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = when {
                    state.isTagsRowVisible -> "Done"
                    state.selectedCategories.isEmpty() -> "+ Tags"
                    else -> "+"
                },
                color = TextSecondary,
                fontSize = TnType.Caption,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** The title and the second line of the running session's summary row. */
data class SessionSummaryText(val title: String, val details: String, val intention: String? = null)

/**
 * What the one-line summary says while a session runs: the title (or a placeholder), and under it the folder and the tags,
 * so the person sees at a glance what the clock is counting. Pure so it can be tested.
 */
fun sessionSummaryText(title: String, folderName: String?, tagNames: List<String>, intention: String = ""): SessionSummaryText {
    val shown = tagNames.take(SESSION_CHIPS_MAX_TAGS)
    val more = tagNames.size - shown.size
    val tags = when {
        shown.isEmpty() -> null
        more > 0 -> shown.joinToString(", ") + " +$more"
        else -> shown.joinToString(", ")
    }
    val details = listOfNotNull(folderName ?: "No folder", tags ?: "No tags").joinToString(" \u00b7 ")
    return SessionSummaryText(title.trim().ifEmpty { "Untitled session" }, details, intention.trim().ifEmpty { null })
}

/** One quiet line for the running session; tapping it opens the title, folder and tags. */
@Composable
fun SessionSummaryRow(state: TimerState, onClick: () -> Unit) {
    val text = sessionSummaryText(state.sessionTitle, state.selectedFolder?.name, state.selectedCategories.map { it.name }, state.intention)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(TnShape.Medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Box(modifier = Modifier.size(10.dp).background(state.selectedCategories.identityColor(TnTheme.colors.untagged), CircleShape))
        Spacer(modifier = Modifier.width(12.dp))
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(text.title, color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(text.details, color = TextSecondary, fontSize = TnType.Caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            text.intention?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Default.Flag, contentDescription = "Intention", tint = TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(it, color = TextSecondary, fontSize = TnType.Caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Edit, contentDescription = "Change title, folder and tags", tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

package com.oblutack.timenote.feature_timer.presentation
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import com.oblutack.timenote.ui.components.ColorDots
import com.oblutack.timenote.ui.components.SymbolText
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.ui.components.TnDropdownMenu
import com.oblutack.timenote.ui.components.TnMenuDivider
import com.oblutack.timenote.ui.components.TnMenuItem
import com.oblutack.timenote.ui.components.TnMenuTone
import com.oblutack.timenote.ui.haptics.rememberHaptics
import com.oblutack.timenote.ui.haptics.Beat
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow

// Bottom sheets used by TimerScreen. Everything is driven by TimerState and reported back
// through onAction, so these composables hold no state of their own.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddNoteSheet(
    state: TimerState,
    customColors: List<Long>,
    onAction: (TimerAction) -> Unit
) {
        val haptics = rememberHaptics()
        val noteFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { noteFocus.requestFocus() } // ready to type as soon as the sheet opens

        ModalBottomSheet(
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            onDismissRequest = { onAction(TimerAction.DismissAddNoteDialog) },
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
            ) {
                Text(if (state.editingNoteId != null) "Edit note" else "Add Note", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(16.dp))
                // The cursor starts after the text, so an edited note can be continued
                var note by remember { mutableStateOf(TextFieldValue(state.dialogNoteText, TextRange(state.dialogNoteText.length))) }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it; onAction(TimerAction.UpdateDialogNoteText(it.text)) },
                    placeholder = { Text("Write note here...", color = TextSecondary) },
                    modifier = Modifier.fillMaxWidth().focusRequester(noteFocus),
                    shape = TnShape.Medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BackgroundDark,
                        unfocusedContainerColor = BackgroundDark,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                Spacer(modifier = Modifier.height(16.dp))
                ColorDots(customColors, selected = state.dialogNoteColor) { color -> onAction(TimerAction.UpdateDialogNoteColor(color)) }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAction(TimerAction.CloseAddNoteDialog) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = { haptics.play(Beat.Tick); onAction(TimerAction.SaveNote) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
                    ) {
                        Text("Save Note")
                    }
                }
            }
        }
}

/**
 * Opened by the "still working?" notification. Closing it (swipe, Back) means "keep going": nothing is ever ended by accident.
 * The three choices end up in the usual summary, where the session can still be checked or taken back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StillWorkingSheet(prompt: StillWorkingPrompt, onAction: (TimerAction) -> Unit) {
    ModalBottomSheet(
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = { onAction(TimerAction.StillWorkingKeepGoing) },
        containerColor = SurfaceDark
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
        ) {
            Text("Still working?", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "This session has been running for ${com.oblutack.timenote.core.humanDuration(prompt.totalSeconds)}." +
                    if (prompt.canTrim) " The last note or break was ${com.oblutack.timenote.core.humanDuration(prompt.sinceLastActivitySeconds)} ago." else "",
                color = TextSecondary,
                fontSize = TnType.BodyLarge
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { onAction(TimerAction.StillWorkingKeepGoing) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
            ) { Text("Keep going") }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { onAction(TimerAction.StillWorkingEndNow) }, modifier = Modifier.fillMaxWidth()) {
                Text("End now", color = TextPrimary)
            }
            if (prompt.canTrim) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { onAction(TimerAction.StillWorkingEndAtLastActivity) }, modifier = Modifier.fillMaxWidth()) {
                    Text("End at last activity", color = TextPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Ends the session where the last note or break was, so the time after it is not counted. You can still check it in the summary.",
                    color = TextSecondary,
                    fontSize = TnType.Caption
                )
            }
        }
    }
}

/** One number of the summary: a caption over a value. */
@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, color = TextSecondary, fontSize = TnType.Caption)
        Spacer(modifier = Modifier.height(4.dp))
        // three clocks side by side: with a large font they would break in the middle
        com.oblutack.timenote.ui.components.LimitFontScale(max = 1.15f) {
            Text(value, color = TextPrimary, fontSize = TnType.Subtitle, fontFamily = TnTheme.mono, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/**
 * Shown every time a session ends. Nothing is saved until here is left: Save saves, closing the sheet saves too (a swipe
 * must never lose a session), "Keep going" takes the end back and "Discard session" throws the session away (after asking).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionSummarySheet(
    state: TimerState,
    summary: SessionSummary,
    onAction: (TimerAction) -> Unit
) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val haptics = rememberHaptics()
        var menuOpen by remember { mutableStateOf(false) }
        var confirmDiscard by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { onAction(TimerAction.SaveSession) },
            sheetState = sheetState,
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
            ) {
                // Everything but Save scrolls; Save stays in sight however many tags there are
                Column(modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Session summary", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More", tint = TextSecondary)
                        }
                        TnDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            TnMenuItem("Keep going", onClick = { menuOpen = false; haptics.play(Beat.Tick); onAction(TimerAction.KeepGoing) })
                            TnMenuDivider()
                            TnMenuItem("Discard session", tone = TnMenuTone.Danger, onClick = { menuOpen = false; confirmDiscard = true })
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = state.sessionTitle,
                    onValueChange = { onAction(TimerAction.UpdateSessionTitle(it)) },
                    placeholder = { Text("Untitled session", color = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = TnShape.Medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BackgroundDark,
                        unfocusedContainerColor = BackgroundDark,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    SummaryStat("Total", com.oblutack.timenote.core.formatDuration(summary.totalSeconds), Modifier.weight(1f))
                    SummaryStat("Focus", com.oblutack.timenote.core.formatDuration(summary.activeSeconds), Modifier.weight(1f))
                    SummaryStat("Breaks", com.oblutack.timenote.core.formatDuration(summary.pauseSeconds), Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (summary.noteCount == 1) "1 note" else "${summary.noteCount} notes",
                    color = TextSecondary,
                    fontSize = TnType.Body
                )
                Spacer(modifier = Modifier.height(24.dp))

                // The folder
                if (state.availableFolders.isNotEmpty()) {
                    Text("Select a folder (Optional):", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(state.availableFolders) { folder ->
                            val isSelected = state.selectedFolder?.id == folder.id
                            Box(
                                modifier = Modifier
                                    .clip(TnShape.Small)
                                    .background(if (isSelected) folder.color.copy(alpha = 0.2f) else SurfaceDark)
                                    .then(
                                        if (isSelected) Modifier.border(1.dp, folder.color, TnShape.Small)
                                        else Modifier.border(1.dp, TextSecondary.copy(alpha = 0.3f), TnShape.Small)
                                    )
                                    .clickable(role = Role.Button) { onAction(TimerAction.SelectFolder(folder)) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).background(folder.color, CircleShape))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(folder.name, color = TextPrimary, fontSize = TnType.Body)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
                // -----------------------------

                // Changed the text to clarify Folders vs Tags
                Text("Select tags (Optional):", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(16.dp))

                // Existing Tags List
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.availableTags.forEach { folder ->
                        val isSelected = state.selectedCategories.any { it.id == folder.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TnShape.Small)
                                .background(if (isSelected) folder.color.copy(alpha = 0.2f) else Color.Transparent)
                                .then(
                                    if (isSelected) Modifier.border(1.dp, folder.color, TnShape.Small)
                                    else Modifier
                                )
                                .clickable(role = Role.Button) { onAction(TimerAction.ToggleCategory(folder)) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(folder.color, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = folder.name,
                                color = TextPrimary,
                                fontSize = TnType.BodyLarge
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(TnShape.Small)
                                .background(SurfaceDark)
                                .border(1.dp, TextSecondary.copy(alpha = 0.5f), TnShape.Small)
                                .clickable(role = Role.Button) { onAction(TimerAction.OpenCreateTagDialog) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "+ New Tag",
                                color = TextSecondary,
                                fontSize = TnType.BodyLarge
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(TnShape.Small)
                                .background(SurfaceDark)
                                .border(1.dp, TextSecondary.copy(alpha = 0.5f), TnShape.Small)
                                .clickable(role = Role.Button) { onAction(TimerAction.OpenManageTagsSheet) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Manage Tags",
                                color = TextSecondary,
                                fontSize = TnType.BodyLarge
                            )
                        }
                    }
                }

                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { onAction(TimerAction.SaveSession) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
                ) {
                    Text("Save")
                }
            }
        }

        if (confirmDiscard) {
            AlertDialog(
                onDismissRequest = { confirmDiscard = false },
                containerColor = SurfaceDark,
                title = { Text("Discard this session?", color = TextPrimary) },
                text = {
                    Text(
                        "Its time${when (summary.noteCount) { 0 -> ""; 1 -> " and 1 note"; else -> " and ${summary.noteCount} notes" }} will be thrown away. This cannot be undone.",
                        color = TextSecondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = { confirmDiscard = false; onAction(TimerAction.DiscardSession) }) {
                        Text("Discard", color = TnTheme.colors.danger)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDiscard = false }) { Text("Cancel", color = TextSecondary) }
                }
            )
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTagSheet(
    state: TimerState,
    customColors: List<Long>,
    onAction: (TimerAction) -> Unit
) {
        ModalBottomSheet(
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            onDismissRequest = { onAction(TimerAction.CloseCreateTagDialog) },
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
            ) {
                Text(if (state.tagBeingEditedId == null) "Create New Tag" else "Edit Tag", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = state.newTagName,
                    onValueChange = { onAction(TimerAction.UpdateNewTagName(it)) },
                    placeholder = { Text("Tag name...", color = TextSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = TnShape.Medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BackgroundDark,
                        unfocusedContainerColor = BackgroundDark,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = state.newTagDescription,
                    onValueChange = { onAction(TimerAction.UpdateNewTagDescription(it)) },
                    placeholder = { Text("Description (Optional)", color = TextSecondary) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                    shape = TnShape.Medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BackgroundDark,
                        unfocusedContainerColor = BackgroundDark,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                ColorDots(customColors, selected = state.newTagColor) { color -> onAction(TimerAction.UpdateNewTagColor(color)) }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAction(TimerAction.CloseCreateTagDialog) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        enabled = state.newTagName.isNotBlank(),
                        onClick = { onAction(TimerAction.SaveNewTag) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
                    ) {
                        Text("Save")
                    }
                }
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageTagsSheet(
    state: TimerState,
    onAction: (TimerAction) -> Unit
) {
        var tagToDelete by remember { mutableStateOf<com.oblutack.timenote.feature_history.domain.TimenoteFolder?>(null) }
        tagToDelete?.let { tag ->
            AlertDialog(
                onDismissRequest = { tagToDelete = null },
                containerColor = SurfaceDark,
                title = { Text("Delete \"${tag.name}\"?", color = TextPrimary) },
                text = { Text("It leaves your list of tags. Sessions that already have it keep it.", color = TextSecondary) },
                confirmButton = {
                    TextButton(onClick = { onAction(TimerAction.DeleteTag(tag.id)); tagToDelete = null }) {
                        Text("Delete", color = TnTheme.colors.danger)
                    }
                },
                dismissButton = { TextButton(onClick = { tagToDelete = null }) { Text("Cancel", color = TextSecondary) } }
            )
        }

        ModalBottomSheet(
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            onDismissRequest = { onAction(TimerAction.CloseManageTagsSheet) },
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
            ) {
                Text(
                    text = "Manage Tags",
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (state.availableTags.isEmpty()) {
                    Text(
                        text = "No custom tags created yet.",
                        color = TextSecondary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                        items(state.availableTags) { tag ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .background(tag.color, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = tag.name,
                                            color = TextPrimary,
                                            fontSize = TnType.BodyLarge
                                        )
                                        val tagDescription = tag.description
                                        if (!tagDescription.isNullOrBlank()) {
                                            Text(
                                                text = tagDescription,
                                                color = TextSecondary.copy(alpha = 0.7f),
                                                fontSize = TnType.Caption,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Row {
                                    IconButton(onClick = { onAction(TimerAction.EditTag(tag)) }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = TextSecondary)
                                    }
                                    IconButton(onClick = { tagToDelete = tag }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TnTheme.colors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
}

/** Text or a link shared from another app while no session runs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedStartSheet(text: String, onStart: () -> Unit, onInbox: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
            Text("Start a session with this?", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("No session is running. It becomes the first note of a new one.", color = TextSecondary, fontSize = TnType.Body)
            Spacer(modifier = Modifier.height(16.dp))
            SymbolText(
                text = com.oblutack.timenote.core.plainText(text),
                color = TextPrimary,
                fontSize = TnType.Body,
                maxLines = 6,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(TnShape.Medium).background(TnTheme.colors.surfaceRaised).padding(16.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor, contentColor = TnTheme.colors.onAccent)
            ) { Text("Start session") }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onInbox, modifier = Modifier.fillMaxWidth()) { Text("Save to Inbox for later", color = TextPrimary) }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cancel", color = TextPrimary) }
        }
    }
}

package com.oblutack.timenote.feature_history.presentation
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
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
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.platform.LocalHapticFeedback
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.forPicking
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign

// Sections and bottom sheets used by TimenoteDetailScreen. State lives in the screen/ViewModel;
// these composables only render and report user intent through callbacks.

@Composable
fun VoiceNotesSection(
    voiceNotes: List<String>,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    playingAudioPath: String?,
    isRecording: Boolean,
    enableHaptics: Boolean,
    onPlay: (String) -> Unit,
    onDelete: (String) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    micUnavailable: Boolean = false,
    /** Voice notes being downloaded from the cloud right now. */
    downloadingAudio: Set<String> = emptySet(),
    audioMessage: String? = null,
    onDismissAudioMessage: () -> Unit = {},
    playback: VoicePlaybackState = VoicePlaybackState(),
    playbackActions: VoicePlaybackActions = VoicePlaybackActions()
) {
    val haptic = LocalHapticFeedback.current
    var voiceNoteToDelete by remember { mutableStateOf<String?>(null) }
    voiceNoteToDelete?.let { path ->
        AlertDialog(
            onDismissRequest = { voiceNoteToDelete = null },
            containerColor = SurfaceDark,
            title = { Text("Delete this voice note?", color = TextPrimary) },
            text = { Text("The recording is removed from this session.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { onDelete(path); voiceNoteToDelete = null }) { Text("Delete", color = TnTheme.colors.danger) }
            },
            dismissButton = { TextButton(onClick = { voiceNoteToDelete = null }) { Text("Cancel", color = TextSecondary) } }
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        // 1. Determine what to show
        val hasManyNotes = voiceNotes.size > 3
        val displayedNotes = if (isExpanded) voiceNotes else voiceNotes.take(3)

        // 2. Render the visible notes
        displayedNotes.forEachIndexed { index, path ->
            val absoluteIndex = voiceNotes.indexOf(path).takeIf { it != -1 }?.plus(1) ?: (index + 1)
            val isPlaying = playingAudioPath == path
            LaunchedEffect(path) { playbackActions.onNeedLength(path) }

            Row(
                modifier = Modifier
                    // REMOVED: .fillMaxWidth()
                    .clip(TnShape.Pill)
                    .background(SurfaceDark)
                    .border(1.dp, DefaultAccentColor.copy(alpha = 0.5f), TnShape.Pill)
                    .clickable(role = Role.Button) { onPlay(path) }
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), // Tighter padding for a sleek pill
                verticalAlignment = Alignment.CenterVertically
                // REMOVED: horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (path in downloadingAudio) {
                    CircularProgressIndicator(
                        color = DefaultAccentColor, strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = DefaultAccentColor,
                        modifier = Modifier.size(20.dp) // Slightly smaller icon
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = clipLabel("Voice Note $absoluteIndex", playback.lengths[path]),
                    color = DefaultAccentColor,
                    fontSize = TnType.Body,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(12.dp))

                // The Trash Can directly attached to the pill
                IconButton(
                    onClick = {
                        if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        voiceNoteToDelete = path
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = TnTheme.colors.danger,
                        modifier = Modifier.size(16.dp) // Tiny trash icon
                    )
                }
            }
            if (playback.activePath == path) {
                VoiceClipControls(
                    progress = playback.progress, speed = playback.speed,
                    onSeek = playbackActions.onSeek, onCycleSpeed = playbackActions.onCycleSpeed,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (audioMessage != null) {
            Text(
                text = audioMessage,
                color = TnTheme.colors.danger,
                fontSize = TnType.Caption,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onDismissAudioMessage() }.padding(bottom = 8.dp)
            )
        }

        // 3. The "Show More" Button
        if (hasManyNotes) {
            Text(
                text = if (isExpanded) "Show Less" else "+ ${voiceNotes.size - 3} More",
                color = TextSecondary,
                fontSize = TnType.Caption,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onToggleExpanded() }
                    .padding(vertical = 8.dp),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // 4. The Record / Add Button
        if (isRecording) {
            Button(
                onClick = { onStopRecording() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TnTheme.colors.danger.copy(alpha = 0.2f),
                    contentColor = TnTheme.colors.danger
                ),
                border = BorderStroke(1.dp, TnTheme.colors.danger),
                shape = TnShape.Pill
                // REMOVED: modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Stop, contentDescription = "Stop", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Recording...")
            }
        } else {
            OutlinedButton(
                onClick = { onStartRecording() },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                shape = TnShape.Pill
                // REMOVED: modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Mic", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("+ Add Voice Note")
            }
            if (micUnavailable) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Voice notes need microphone permission. Allow it in the app's system settings.",
                    color = TnTheme.colors.danger,
                    fontSize = TnType.Caption
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerSheet(
    folders: List<ProjectFolder>,
    currentFolderId: String?,
    onAssign: (String?) -> Unit,
    onDismiss: () -> Unit
) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = SurfaceDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
            ) {
                Text("Move to Folder", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                if (currentFolderId != null) {
                    OutlinedButton(
                        onClick = {
                            onAssign(null)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, TnTheme.colors.danger),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TnTheme.colors.danger)
                    ) {
                        Text("Remove from Folder")
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(folders.forPicking(currentFolderId)) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    onAssign(folder.id)
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(folder.color))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(folder.name, color = TextPrimary, fontSize = TnType.BodyLarge)
                        }
                    }
                }
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTagsSheet(
    allTags: List<TimenoteFolder>,
    selected: List<TimenoteFolder>,
    onToggle: (TimenoteFolder) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            // fully expanded, so the Save button below the list is always visible
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceDark
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
                Text("Edit Tags", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    items(allTags) { tag ->
                        val isSelected = selected.any { it.id == tag.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TnShape.Small)
                                .clickable(role = Role.Button) { onToggle(tag) }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(tag.color))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(tag.name, color = TextPrimary, fontSize = TnType.BodyLarge)
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = tag.color)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = DefaultAccentColor)
                ) {
                    Text("Save Tags", color = TnTheme.colors.onAccent)
                }
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DescriptionEditorSheet(
    text: TextFieldValue,
    onTextChange: (TextFieldValue) -> Unit,
    otherTimenotes: List<Timenote>,
    focusRequester: FocusRequester,
    enableHaptics: Boolean,
    /** True when the text differs from what is saved. */
    hasChanges: Boolean,
    /** The sheet was closed without choosing: swipe down, tap outside, Back. What was typed is kept, never thrown away. */
    onDismiss: () -> Unit,
    /** The Cancel button: discards the changes (after asking, when there are any). */
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var confirmDiscard by remember { mutableStateOf(false) }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = SurfaceDark,
            title = { Text("Discard your changes?", color = TextPrimary) },
            text = { Text("What you typed in this note will be lost.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onCancel() }) { Text("Discard", color = TnTheme.colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing", color = DefaultAccentColor) }
            }
        )
    }

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = SurfaceDark,
        ) {
            Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.95f).padding(horizontal = 16.dp, vertical = 8.dp)) {

                // --- TOP BAR ---
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { if (hasChanges) confirmDiscard = true else onCancel() }) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Text("Edit Note", color = TextPrimary, fontSize = TnType.Subtitle, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        if (enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSave()
                    }) {
                        Text("Save", color = DefaultAccentColor, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // --- PREMIUM MARKDOWN TOOLBAR ---
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center, // Centers the buttons!
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val btnModifier = Modifier.size(44.dp).clip(TnShape.Medium).background(BackgroundDark).border(1.dp, TextSecondary.copy(alpha=0.15f), TnShape.Medium)

                    Box(
                        modifier = btnModifier.clickable(role = Role.Button) {
                            val s = text.selection.start
                            val e = text.selection.end
                            val t = text.text
                            val newText = t.substring(0, s) + "**" + t.substring(s, e) + "**" + t.substring(e)
                            onTextChange(text.copy(text = newText, selection = TextRange(e + 4)))
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("B", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = TnType.Subtitle) }

                    Spacer(modifier = Modifier.width(16.dp)) // Nice gap between buttons

                    Box(
                        modifier = btnModifier.clickable(role = Role.Button) {
                            val s = text.selection.start
                            val e = text.selection.end
                            val t = text.text
                            val newText = t.substring(0, s) + "_" + t.substring(s, e) + "_" + t.substring(e)
                            onTextChange(text.copy(text = newText, selection = TextRange(e + 2)))
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("I", color = TextPrimary, fontStyle = FontStyle.Italic, fontSize = TnType.Subtitle) }

                    Spacer(modifier = Modifier.width(16.dp))

                    Box(
                        modifier = btnModifier.clickable(role = Role.Button) {
                            val s = text.selection.start
                            val t = text.text
                            val newText = t.substring(0, s) + "# " + t.substring(s)
                            onTextChange(text.copy(text = newText, selection = TextRange(s + 2)))
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("H1", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = TnType.BodyLarge) }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Checklist Button
                    Box(
                        modifier = btnModifier.clickable(role = Role.Button) {
                            val s = text.selection.start
                            val t = text.text
                            val newText = t.substring(0, s) + "- [ ] " + t.substring(s)
                            onTextChange(text.copy(text = newText, selection = TextRange(s + 6)))
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("[ ]", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = TnType.Body) }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Bullet List Button
                    Box(
                        modifier = btnModifier.clickable(role = Role.Button) {
                            val s = text.selection.start
                            val t = text.text
                            val newText = t.substring(0, s) + "- " + t.substring(s)
                            onTextChange(text.copy(text = newText, selection = TextRange(s + 2)))
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("•", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = TnType.Subtitle) }
                }

                Spacer(modifier = Modifier.height(8.dp))
                // Subtle divider line under the toolbar
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TextSecondary.copy(alpha=0.1f)))

                // --- AUTO SUGGEST LOGIC ---
                val cursorPosition = text.selection.start
                val textUntilCursor = text.text.substring(0, cursorPosition.coerceAtMost(text.text.length))
                val lastAtIndex = textUntilCursor.lastIndexOf('@')

                var mentionQuery: String? = null
                if (lastAtIndex != -1) {
                    val queryPart = textUntilCursor.substring(lastAtIndex + 1)
                    // If there are no newlines or closing brackets, and it's less than 30 chars, trigger search!
                    if (!queryPart.contains("\n") && !queryPart.contains("]") && queryPart.length < 30) {
                        mentionQuery = queryPart
                    }
                }

                AnimatedVisibility(visible = mentionQuery != null) {
                    val suggestions = otherTimenotes.filter { it.title.contains(mentionQuery ?: "", ignoreCase = true) }.take(4) // Show top 4 suggestions

                    if (suggestions.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .clip(TnShape.Small)
                                .background(BackgroundDark)
                                .border(1.dp, DefaultAccentColor.copy(alpha=0.5f), TnShape.Small)
                        ) {
                            items(suggestions) { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) {
                                            // INJECT THE SMART LINK!
                                            val t = text.text
                                            val insertText = "@[${suggestion.title}](${suggestion.id}) "
                                            val newText = t.substring(0, lastAtIndex) + insertText + t.substring(cursorPosition)
                                            onTextChange(text.copy(
                                                text = newText,
                                                selection = TextRange(lastAtIndex + insertText.length)
                                            ))
                                        }
                                        .padding(12.dp)
                                ) {
                                    Text(suggestion.title, color = TextPrimary, fontSize = TnType.Body)
                                }
                            }
                        }
                    }
                }

                // --- THE TEXT EDITOR ---
                // Automatically request focus to pop up the keyboard
                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp).focusRequester(focusRequester),
                    placeholder = { Text("Start typing...", color = TextSecondary) },
                    textStyle = TextStyle(fontSize = TnType.Subtitle, color = TextPrimary, lineHeight = 28.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent, // Completely invisible borders
                        unfocusedBorderColor = Color.Transparent,
                    )
                )
            }
        }
}

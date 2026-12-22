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
                if (allTags.isEmpty()) {
                    Text("No tags yet. Create one on the Timer, under Tags.", color = TextSecondary, fontSize = TnType.Body)
                }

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

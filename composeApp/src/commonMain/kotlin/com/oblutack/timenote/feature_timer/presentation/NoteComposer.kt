package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/**
 * The note bar of the running session: type, Send (or the keyboard's Send key), and it is on the timeline; the field stays
 * ready for the next one. The label chips show while the bar is in use, so they take no room otherwise.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteComposer(state: TimerState, onAction: (TimerAction) -> Unit, onFocusChange: (Boolean) -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    val canSend = state.composerText.isNotBlank()
    val showLabels = focused || state.composerText.isNotEmpty() || state.composerLabel != null

    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(visible = showLabels) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NoteLabel.entries.forEach { label ->
                    val selected = state.composerLabel == label
                    val color = noteLabelColor(label)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(TnShape.Pill)
                            .background(if (selected) color.copy(alpha = 0.2f) else SurfaceDark)
                            .border(1.dp, if (selected) color else Color.Transparent, TnShape.Pill)
                            .clickable(role = Role.Button) { onAction(TimerAction.ToggleComposerLabel(label)) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(noteLabelIcon(label), contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label.displayName, color = if (selected) TextPrimary else TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.composerText,
                onValueChange = { onAction(TimerAction.UpdateComposerText(it)) },
                placeholder = { Text("Add a note", color = TextSecondary) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onAction(TimerAction.SendComposerNote) }),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused; onFocusChange(it.isFocused) },
                shape = TnShape.Medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            IconButton(onClick = { onAction(TimerAction.SendComposerNote) }, enabled = canSend) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Add note",
                    tint = if (canSend) TnTheme.colors.accent else TextSecondary.copy(alpha = 0.4f)
                )
            }
        }
    }
}

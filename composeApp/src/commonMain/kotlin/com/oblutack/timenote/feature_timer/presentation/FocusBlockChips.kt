package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_timer.domain.FOCUS_BLOCK_PRESETS
import com.oblutack.timenote.feature_timer.domain.MAX_FOCUS_BLOCK_MINUTES
import com.oblutack.timenote.feature_timer.domain.blockLength
import com.oblutack.timenote.feature_timer.domain.cleanFocusBlockMinutes
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/**
 * The optional length of a focus block: 25, 50 or 90 minutes in one tap, or a length typed in. Tapping the chosen one again
 * takes it off. Without a block the session is a plain one, as before.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusBlockChips(state: TimerState, onAction: (TimerAction) -> Unit, modifier: Modifier = Modifier) {
    var customOpen by remember { mutableStateOf(false) }
    val target = state.targetMinutes
    val customChosen = target != null && target !in FOCUS_BLOCK_PRESETS
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FOCUS_BLOCK_PRESETS.forEach { minutes ->
            BlockChip("$minutes min", selected = target == minutes) { onAction(TimerAction.SetFocusTarget(minutes)) }
        }
        BlockChip(if (customChosen) blockLength(target!!) else "Custom", selected = customChosen) { customOpen = true }
    }
    if (customOpen) {
        CustomBlockDialog(
            initial = if (customChosen) target else null,
            onDismiss = { customOpen = false },
            onConfirm = { minutes -> customOpen = false; onAction(TimerAction.SetFocusTarget(minutes)) },
            onClear = if (customChosen) ({ customOpen = false; onAction(TimerAction.SetFocusTarget(null)) }) else null
        )
    }
}

@Composable
private fun BlockChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = TnTheme.colors.accent
    Text(
        text = label,
        color = if (selected) accent else TextPrimary,
        fontSize = TnType.Caption,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(TnShape.Pill)
            .background(if (selected) accent.copy(alpha = 0.16f) else SurfaceDark)
            .border(1.dp, if (selected) accent else TextSecondary.copy(alpha = 0.3f), TnShape.Pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun CustomBlockDialog(initial: Int?, onDismiss: () -> Unit, onConfirm: (Int) -> Unit, onClear: (() -> Unit)?) {
    var text by remember { mutableStateOf(initial?.toString() ?: "") }
    val minutes = cleanFocusBlockMinutes(text.toIntOrNull())
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Focus block", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { new -> text = new.filter { it.isDigit() }.take(3) },
                label = { Text("Minutes (1 to $MAX_FOCUS_BLOCK_MINUTES)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = text.isNotEmpty() && minutes == null
            )
        },
        confirmButton = { TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) { Text("Set") } },
        dismissButton = {
            if (onClear != null) TextButton(onClick = onClear) { Text("Remove", color = TnTheme.colors.onBackgroundMuted) } else TextButton(onClick = onDismiss) { Text("Cancel", color = TnTheme.colors.onBackgroundMuted) }
        }
    )
}

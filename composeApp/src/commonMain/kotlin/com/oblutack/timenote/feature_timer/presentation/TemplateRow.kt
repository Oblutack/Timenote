package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_timer.domain.SessionTemplate
import com.oblutack.timenote.feature_timer.domain.checklistFromLines
import com.oblutack.timenote.feature_timer.domain.checklistToLines
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/** The saved templates as chips, placed in the idle timer's sideways-scrolling row. A tap fills the timer; a long press edits one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowScope.TemplateChips(templates: List<SessionTemplate>, onApply: (SessionTemplate) -> Unit, onEdit: (SessionTemplate) -> Unit) {
    templates.forEach { t ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(TnShape.Pill)
                .background(SurfaceDark)
                .combinedClickable(role = Role.Button, onLongClickLabel = "Edit template", onLongClick = { onEdit(t) }, onClick = { onApply(t) })
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Default.Bookmark, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(t.name, color = TextPrimary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
        }
    }
}

/**
 * Names a new template or edits one: its name and, one item per line, the checklist the session starts with.
 * [existing] null means a new template. [onDelete] is offered when editing.
 */
@Composable
fun TemplateDialog(
    existing: SessionTemplate?,
    suggestedName: String,
    summary: String,
    onSave: (name: String, checklistMarkdown: String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: suggestedName) }
    var checklist by remember { mutableStateOf(existing?.let { checklistToLines(it.checklist) }.orEmpty()) }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = TnTheme.colors.surfaceRaised, unfocusedContainerColor = TnTheme.colors.surfaceRaised,
        focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = TnShape.Large,
        title = { Text(if (existing == null) "Save as template" else "Edit template", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(summary, color = TextSecondary, fontSize = TnType.Caption)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) },
                    placeholder = { Text("Name, e.g. Gym: legs", color = TextSecondary) },
                    singleLine = true, shape = TnShape.Medium, colors = colors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = checklist, onValueChange = { checklist = it.take(2000) },
                    placeholder = { Text("Checklist (optional), one item per line", color = TextSecondary) },
                    minLines = 3, maxLines = 6, shape = TnShape.Medium, colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("It lives on this phone only. The checklist becomes the first lines of the session's text.", color = TextSecondary, fontSize = TnType.Caption)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim().ifBlank { suggestedName.ifBlank { "Template" } }, checklistFromLines(checklist)) }) {
                Text("Save", color = TnTheme.colors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = TnTheme.colors.danger) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
            }
        }
    )
}

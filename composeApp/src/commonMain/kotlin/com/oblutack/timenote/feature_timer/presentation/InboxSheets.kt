package com.oblutack.timenote.feature_timer.presentation

import com.oblutack.timenote.feature_timer.domain.MAX_INBOX_ITEMS
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.core.clockText
import com.oblutack.timenote.feature_history.domain.dayNumberLabel
import com.oblutack.timenote.feature_timer.domain.InboxItem
import com.oblutack.timenote.feature_timer.domain.MAX_INBOX_TEXT
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private fun stampText(millis: Long): String {
    val local = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())
    return dayNumberLabel(local.date.toEpochDays().toInt()) + " \u00B7 " + clockText(local.hour * 60 + local.minute)
}

/** Types a quick note into the Inbox when no session is running. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxAddSheet(isFull: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
            Text("Add to Inbox", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            if (isFull) Text("Your Inbox is full ($MAX_INBOX_ITEMS notes). Use or delete one there first.", color = TnTheme.colors.danger, fontSize = TnType.Caption)
            else Text("No session is running. Keep the thought here and use it later.", color = TextSecondary, fontSize = TnType.Caption)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(MAX_INBOX_TEXT) },
                placeholder = { Text("Write a note...", color = TextSecondary) },
                shape = TnShape.Medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = BackgroundDark, unfocusedContainerColor = BackgroundDark,
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { onSave(text) }, enabled = text.isNotBlank() && !isFull, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Save to Inbox") }
        }
    }
}

/**
 * The Inbox: every waiting note with what can be done with it. While a session runs a note can be added to it; otherwise it can start
 * one. Either way it can be added to the text of one of the latest saved sessions, and it is removed from the Inbox once used.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InboxSheet(
    items: List<InboxItem>,
    isRunning: Boolean,
    recentSessions: List<Timenote>,
    onUse: (InboxItem) -> Unit,
    onAttach: (InboxItem, Timenote) -> Unit,
    onDelete: (InboxItem) -> Unit,
    onDismiss: () -> Unit
) {
    var attachingTo by remember { mutableStateOf<InboxItem?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Inbox", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("Notes you took while no session ran.", color = TextSecondary, fontSize = TnType.Caption)
            Spacer(modifier = Modifier.height(16.dp))
            if (items.isEmpty()) {
                Text("Nothing waiting.", color = TextSecondary, fontSize = TnType.Body)
            }
            items.forEach { item ->
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(TnShape.Medium).background(TnTheme.colors.surfaceRaised).padding(16.dp)) {
                    Text(item.text, color = TextPrimary, fontSize = TnType.Body, maxLines = 8, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(stampText(item.createdAt), color = TextSecondary, fontSize = TnType.Caption)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        InboxAction(if (isRunning) "Add to this session" else "Start a session") { onUse(item) }
                        if (recentSessions.isNotEmpty()) InboxAction(if (attachingTo?.id == item.id) "Choose below" else "Add to a saved session") {
                            attachingTo = if (attachingTo?.id == item.id) null else item
                        }
                        InboxAction("Delete", danger = true) { onDelete(item) }
                    }
                    if (attachingTo?.id == item.id) {
                        Spacer(modifier = Modifier.height(8.dp))
                        recentSessions.forEach { s ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clip(TnShape.Small).clickable(role = Role.Button) { onAttach(item, s); attachingTo = null }.padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(s.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.padding(start = 8.dp))
                                Text(stampText(s.createdAt), color = TextSecondary, fontSize = TnType.Caption, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxAction(label: String, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = if (danger) TnTheme.colors.danger else TnTheme.colors.accent, fontSize = TnType.Body, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

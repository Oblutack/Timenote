package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.PlatformThemeHost
import com.oblutack.timenote.di.AppContainer
import com.oblutack.timenote.feature_timer.domain.MAX_INBOX_TEXT
import com.oblutack.timenote.feature_timer.domain.cleanInboxText
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.PlatformTheme
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.coroutines.launch

/**
 * The small floating editor opened by the home-screen Quick note widget: a note goes into the running session, or into the Inbox when
 * none runs. [onClose] gets what to tell the person ("Added to your session"), or null when nothing was saved.
 */
@Composable
fun QuickNoteScreen(container: AppContainer, platformTheme: PlatformTheme, onClose: (String?) -> Unit) {
    PlatformThemeHost(container, platformTheme) {
        val engine = container.timerEngine
        val running by engine.state.collectAsState()
        val scope = rememberCoroutineScope()
        QuickNoteCard(
            running = running.isRunning,
            onSave = { raw ->
                val text = cleanInboxText(raw)
                if (text == null) { onClose(null); return@QuickNoteCard }
                scope.launch {
                    if (engine.state.value.isRunning) {
                        engine.onAction(TimerAction.AddNoteText(text))
                        onClose("Added to your session")
                    } else if (container.inboxRepository.add(text)) {
                        onClose("Saved to your Inbox")
                    } else {
                        onClose("Your Inbox is full")
                    }
                }
            },
            onCancel = { onClose(null) }
        )
    }
}

/** The card itself: a title that says where the note goes, a field that is ready to type in, Cancel and Save. */
@Composable
fun QuickNoteCard(running: Boolean, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // a tap outside the card closes it, like a dialog
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel)
            .statusBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 48.dp)
                .background(SurfaceDark, TnShape.Card)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(20.dp)
        ) {
            Text(if (running) "Add to the session" else "Add to Inbox", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                if (running) "A note on the timeline of the session that is running." else "No session is running. Keep the thought here and use it later.",
                color = TextSecondary, fontSize = TnType.Caption
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(MAX_INBOX_TEXT) },
                placeholder = { Text("Write a note...", color = TextSecondary) },
                shape = TnShape.Medium, minLines = 2, maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = BackgroundDark, unfocusedContainerColor = BackgroundDark,
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancel", color = TextSecondary) }
                Spacer(modifier = Modifier.padding(start = 8.dp))
                Button(
                    onClick = { onSave(text) }, enabled = text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
                ) { Text(if (running) "Add note" else "Save to Inbox") }
            }
        }
    }
}

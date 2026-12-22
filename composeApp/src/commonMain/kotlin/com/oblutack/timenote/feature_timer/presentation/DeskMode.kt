package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oblutack.timenote.ui.theme.DarkTnColors
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnType

/** How bright the text is in Desk mode: it is meant for a dark room and a glance from a distance. */
private const val DESK_TEXT_ALPHA = 0.8f

/**
 * Desk mode: the clock alone, big and dimmed, for a phone standing on a desk. Always dark whatever the theme. The
 * platform keeps the screen awake and turns it to landscape while this is open (see ScreenController).
 */
@Composable
fun DeskMode(
    state: TimerState,
    onPauseResume: () -> Unit,
    onAddNote: () -> Unit,
    onClose: () -> Unit
) {
    val colors = DarkTnColors
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (state.isPaused) "ON A BREAK" else state.sessionTitle.ifBlank { "Untitled session" }.uppercase(),
                    color = (if (state.isPaused) colors.pause else colors.onBackgroundMuted).copy(alpha = DESK_TEXT_ALPHA),
                    fontSize = TnType.Body, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                RollingClock(
                    text = if (state.isPaused) state.currentPauseTime else state.displayTime,
                    color = (if (state.isPaused) colors.pause else colors.onBackground).copy(alpha = DESK_TEXT_ALPHA),
                    fontFamily = null,
                    maxFontSize = 180.sp,
                    minFontSize = 40.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.isPaused) {
                    Text(
                        text = "SESSION ${state.displayTime}",
                        color = colors.onBackgroundMuted.copy(alpha = DESK_TEXT_ALPHA),
                        fontSize = TnType.Body, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp
                    )
                }
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onPauseResume,
                        shape = TnShape.Large,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onBackgroundMuted),
                        border = BorderStroke(1.dp, colors.onBackgroundMuted.copy(alpha = 0.5f))
                    ) {
                        Icon(if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.isPaused) "Resume" else "Pause")
                    }
                    OutlinedButton(
                        onClick = onAddNote,
                        shape = TnShape.Large,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onBackgroundMuted),
                        border = BorderStroke(1.dp, colors.onBackgroundMuted.copy(alpha = 0.5f))
                    ) { Text("+ Note") }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close Desk mode", tint = colors.onBackgroundMuted)
            }
        }
    }
}

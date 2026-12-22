package com.oblutack.timenote.feature_settings.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.oblutack.timenote.core.DoNotDisturb
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/** What the row under the switch says: nothing extra, or that the phone's access is still missing. */
fun silenceSessionsHint(enabled: Boolean, hasAccess: Boolean): String =
    if (enabled && !hasAccess) "Needs Do Not Disturb access. Tap here to allow it in the system settings."
    else "Turns on Do Not Disturb while a session runs, and off again when it ends."

/** The "Timer" part of Settings. Shown only where the phone has Do Not Disturb to control. */
@Composable
fun TimerSettingsSection(dnd: DoNotDisturb, enabled: Boolean, onEnabled: (Boolean) -> Unit) {
    var hasAccess by remember { mutableStateOf(dnd.hasAccess()) }
    var explaining by remember { mutableStateOf(false) }
    // coming back from the system screen: the access may have been granted
    LifecycleResumeEffect(Unit) {
        hasAccess = dnd.hasAccess()
        onPauseOrDispose { }
    }

    Text("TIMER", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(16.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TnShape.Card)
            .background(SurfaceDark)
            .clickable(role = Role.Button, enabled = enabled && !hasAccess) { dnd.openAccessScreen() }
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text("Silence notifications during sessions", color = TextPrimary, fontSize = TnType.BodyLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                silenceSessionsHint(enabled, hasAccess),
                color = if (enabled && !hasAccess) TnTheme.colors.danger else TextSecondary,
                fontSize = TnType.Caption
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = { wanted ->
                if (!wanted) onEnabled(false)
                else if (hasAccess) onEnabled(true)
                else explaining = true // Android needs the person's permission first: say why before the system screen
            },
            colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
        )
    }

    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            containerColor = SurfaceDark,
            title = { Text("Allow Do Not Disturb access", color = TextPrimary) },
            text = {
                Text(
                    "To silence notifications during a session, Android needs your permission. On the next screen, open Timenote " +
                        "and allow Do Not Disturb access.\n\n" +
                        "Only what your phone's own Do Not Disturb settings allow (alarms, starred contacts) still comes through. " +
                        "If Do Not Disturb is already on, Timenote leaves it alone, and it only turns it off again if it turned it on.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    explaining = false
                    onEnabled(true)
                    dnd.openAccessScreen()
                }) { Text("Open settings", color = DefaultAccentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text("Not now", color = TextSecondary) } }
        )
    }
}

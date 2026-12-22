package com.oblutack.timenote.feature_settings.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.LocalPermissionAsker
import com.oblutack.timenote.core.MINUTES_PER_DAY
import com.oblutack.timenote.core.ReminderSettings
import com.oblutack.timenote.feature_history.domain.clockText
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

private const val STEP_MINUTES = 15

/**
 * Settings > Reminders. All off until switched on; each has its own time, quiet hours silence all of them, and never more than one a day.
 * The first switch turned on asks for the notification permission.
 */
@Composable
fun RemindersCard(settings: ReminderSettings, onChange: ((ReminderSettings) -> ReminderSettings) -> Unit) {
    val asker = LocalPermissionAsker.current
    // turning a reminder on needs the permission to show it; turning one off or changing a time does not
    fun turnOn(change: (ReminderSettings) -> ReminderSettings) = asker.notifications { onChange(change) }

    Column(modifier = Modifier.fillMaxWidth().clip(TnShape.Card).background(SurfaceDark).padding(16.dp)) {
        Text("All off until you switch them on. At most one a day, except Next up.", color = TextSecondary, fontSize = TnType.Caption)

        Spacer(modifier = Modifier.height(16.dp))
        ReminderSwitch(
            title = "Streak at risk",
            hint = "\"No session yet today. Your streak is 11 days.\" Only when there is a streak to lose, and not on your days off.",
            checked = settings.streakOn,
            onChecked = { on -> if (on) turnOn { it.copy(streakOn = true) } else onChange { it.copy(streakOn = false) } }
        )
        if (settings.streakOn) TimeStepper("Remind me at", settings.streakMinute) { m -> onChange { it.copy(streakMinute = m) } }

        Spacer(modifier = Modifier.height(16.dp))
        ReminderSwitch(
            title = "Weekly review ready",
            hint = "Sunday, with the week's total. Opens Insights.",
            checked = settings.weeklyOn,
            onChecked = { on -> if (on) turnOn { it.copy(weeklyOn = true) } else onChange { it.copy(weeklyOn = false) } }
        )
        if (settings.weeklyOn) TimeStepper("Sunday at", settings.weeklyMinute) { m -> onChange { it.copy(weeklyMinute = m) } }

        Spacer(modifier = Modifier.height(16.dp))
        ReminderSwitch(
            title = "Wrap up the day",
            hint = "An evening nudge on days you worked, with the open checklist items. Opens the Day page to plan tomorrow.",
            checked = settings.shutdownOn,
            onChecked = { on -> if (on) turnOn { it.copy(shutdownOn = true) } else onChange { it.copy(shutdownOn = false) } }
        )
        if (settings.shutdownOn) TimeStepper("Remind me at", settings.shutdownMinute) { m -> onChange { it.copy(shutdownMinute = m) } }

        Spacer(modifier = Modifier.height(16.dp))
        ReminderSwitch(
            title = "Next up",
            hint = "A nudge for the session you planned on the Day page the evening before, with a Start button. Silent if nothing is planned or you already worked today.",
            checked = settings.nextUpOn,
            onChecked = { on -> if (on) turnOn { it.copy(nextUpOn = true) } else onChange { it.copy(nextUpOn = false) } }
        )
        if (settings.nextUpOn) TimeStepper("Remind me at", settings.nextUpMinute) { m -> onChange { it.copy(nextUpMinute = m) } }

        Spacer(modifier = Modifier.height(16.dp))
        ReminderSwitch(
            title = "Quiet hours",
            hint = "No reminder is sent inside these hours.",
            checked = settings.quietOn,
            onChecked = { on -> onChange { it.copy(quietOn = on) } }
        )
        if (settings.quietOn) {
            TimeStepper("From", settings.quietStartMinute) { m -> onChange { it.copy(quietStartMinute = m) } }
            TimeStepper("Until", settings.quietEndMinute) { m -> onChange { it.copy(quietEndMinute = m) } }
        }
    }
}

@Composable
private fun ReminderSwitch(title: String, hint: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, color = TextPrimary, fontSize = TnType.Body, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(hint, color = TextSecondary, fontSize = TnType.Caption)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(checkedThumbColor = TnTheme.colors.onAccent, checkedTrackColor = DefaultAccentColor)
        )
    }
}

/** A time of day with minus and plus in quarter-hour steps; it wraps around midnight. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TimeStepper(label: String, minute: Int, onChange: (Int) -> Unit) {
    // with a large font the label and the stepper do not fit side by side: the stepper goes to the next line
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = TnType.Body)
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepChip("\u2212") { onChange((minute - STEP_MINUTES + MINUTES_PER_DAY) % MINUTES_PER_DAY) }
            Text(
                clockText(minute), color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 72.dp).padding(horizontal = 8.dp)
            )
            StepChip("+") { onChange((minute + STEP_MINUTES) % MINUTES_PER_DAY) }
        }
    }
}

@Composable
private fun StepChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(TnShape.Pill).background(TnTheme.colors.surfaceRaised).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = TextPrimary, fontSize = TnType.Body) }
}

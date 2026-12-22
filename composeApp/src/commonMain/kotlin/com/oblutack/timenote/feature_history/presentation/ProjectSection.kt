package com.oblutack.timenote.feature_history.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.ProjectStats
import com.oblutack.timenote.feature_history.domain.dayNumberLabel
import com.oblutack.timenote.feature_history.domain.deadlineText
import com.oblutack.timenote.feature_history.domain.lastActivityText
import com.oblutack.timenote.ui.components.PillTextField
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** The project part of a folder's screen: time this week and in total, the budget, the deadline and the last weeks as bars. */
@Composable
fun ProjectHeader(folder: ProjectFolder, stats: ProjectStats, today: LocalDate, zone: TimeZone, onEdit: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TnShape.Card)
            .background(SurfaceDark)
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Stat("This week", humanDuration(stats.weekSeconds), Modifier.weight(1f))
            Stat("Total", humanDuration(stats.totalSeconds), Modifier.weight(1f))
            Stat("Sessions", stats.sessionCount.toString(), Modifier.weight(1f))
        }
        stats.lastActivity?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Last session ${lastActivityText(it, today, zone)}", color = TextSecondary, fontSize = TnType.Caption)
        }

        val budget = folder.budgetHours
        val fraction = stats.budgetFraction
        if (budget != null && fraction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            val over = fraction > 1.0
            Text(
                "${humanDuration(stats.totalSeconds)} of $budget h" + if (over) " \u00B7 over budget" else " \u00B7 ${(fraction * 100).toInt()}%",
                color = if (over) TnTheme.colors.danger else TextPrimary, fontSize = TnType.Body
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(TnShape.Pill).background(TnTheme.colors.surfaceRaised)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0.0, 1.0).toFloat())
                        .height(8.dp)
                        .clip(TnShape.Pill)
                        .background(if (over) TnTheme.colors.danger else folder.color)
                )
            }
        }

        val deadline = folder.deadlineDay
        val daysLeft = stats.daysLeft
        if (deadline != null && daysLeft != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "${dayNumberLabel(deadline)} \u00B7 ${deadlineText(daysLeft)}",
                color = if (daysLeft < 0) TnTheme.colors.danger else TextPrimary, fontSize = TnType.Body
            )
        }

        if (stats.perWeek.any { it > 0 }) {
            Spacer(modifier = Modifier.height(16.dp))
            Text("LAST ${stats.perWeek.size} WEEKS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(8.dp))
            WeekBars(stats.perWeek, folder)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Project settings",
            color = DefaultAccentColor, fontSize = TnType.Body, fontWeight = FontWeight.Medium,
            modifier = Modifier.clickable(role = Role.Button, onClick = onEdit).padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(label, color = TextSecondary, fontSize = TnType.Caption)
        Text(value, color = TextPrimary, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun WeekBars(perWeek: List<Int>, folder: ProjectFolder) {
    val max = (perWeek.maxOrNull() ?: 0).coerceAtLeast(1)
    val track = TnTheme.colors.surfaceRaised
    val description = "Hours of work in the last ${perWeek.size} weeks, oldest first: " + perWeek.joinToString(", ") { humanDuration(it) }
    Canvas(modifier = Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = description }) {
        val gap = 6.dp.toPx()
        val barWidth = (size.width - gap * (perWeek.size - 1)) / perWeek.size
        perWeek.forEachIndexed { i, seconds ->
            val x = i * (barWidth + gap)
            drawRoundRect(track, Offset(x, 0f), Size(barWidth, size.height), CornerRadius(4.dp.toPx()))
            if (seconds > 0) {
                val h = (size.height * seconds / max).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    color = folder.color.copy(alpha = if (i == perWeek.lastIndex) 1f else 0.55f),
                    topLeft = Offset(x, size.height - h), size = Size(barWidth, h), cornerRadius = CornerRadius(4.dp.toPx())
                )
            }
        }
    }
}

private const val MAX_BUDGET_HOURS = 99_999

/** Budget, deadline and archive for one folder. [onSave] gets the new budget in hours and the deadline day number (null = none). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectSettingsSheet(
    folder: ProjectFolder,
    today: LocalDate,
    onSave: (budgetHours: Int?, deadlineDay: Int?) -> Unit,
    onToggleArchived: () -> Unit,
    onDismiss: () -> Unit
) {
    var budgetText by remember { mutableStateOf(folder.budgetHours?.toString().orEmpty()) }
    var deadline by remember { mutableStateOf(folder.deadlineDay) }
    val todayNumber = today.toEpochDays().toInt()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Project settings", color = TextPrimary, fontSize = TnType.Title, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(folder.name, color = TextSecondary, fontSize = TnType.Caption)

            Spacer(modifier = Modifier.height(20.dp))
            Text("TIME BUDGET (HOURS)", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(8.dp))
            PillTextField(
                value = budgetText,
                onValueChange = { budgetText = it.filter(Char::isDigit).take(5) },
                hint = "No budget",
                modifier = Modifier.fillMaxWidth(),
                keyboardType = KeyboardType.Number
            )

            Spacer(modifier = Modifier.height(20.dp))
            Text("DEADLINE", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(8.dp))
            val current = deadline
            if (current == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingChip("No deadline", true) {}
                    SettingChip("In 1 week", false) { deadline = todayNumber + 7 }
                    SettingChip("In 1 month", false) { deadline = todayNumber + 30 }
                }
            } else {
                Text(dayNumberLabel(current), color = TextPrimary, fontSize = TnType.Headline, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingChip("\u2212 week", false) { deadline = current - 7 }
                    SettingChip("\u2212 day", false) { deadline = current - 1 }
                    SettingChip("+ day", false) { deadline = current + 1 }
                    SettingChip("+ week", false) { deadline = current + 7 }
                    SettingChip("Remove", false) { deadline = null }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { onSave(budgetText.toIntOrNull()?.takeIf { it in 1..MAX_BUDGET_HOURS }, deadline) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TnTheme.colors.accent, contentColor = TnTheme.colors.onAccent)
            ) { Text("Save") }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                if (folder.isArchived) "Unarchive this folder" else "Archive this folder",
                color = TextPrimary, fontSize = TnType.BodyLarge,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggleArchived).padding(vertical = 12.dp)
            )
            Text(
                if (folder.isArchived) "It shows in the pickers again." else "A finished project: its sessions stay, but it is left out of the folder pickers.",
                color = TextSecondary, fontSize = TnType.Caption
            )
        }
    }
}

@Composable
private fun SettingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(TnShape.Pill)
            .background(if (selected) DefaultAccentColor else TnTheme.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) TnTheme.colors.onAccent else TextPrimary, fontSize = TnType.Body, maxLines = 1)
    }
}

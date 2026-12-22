package com.oblutack.timenote.feature_history.presentation

import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.core.dayDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.feature_insights.domain.intensityLevel
import com.oblutack.timenote.feature_insights.domain.intensityLimits
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

private const val DAYS_SHOWN = 14
private val LEVEL_ALPHA = listOf(0.28f, 0.5f, 0.75f, 1f)
private val WEEKDAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

/**
 * The last 14 days as a slim row at the top of History: each day shaded by how much was worked. Tapping a day shows only
 * that day in the list (tapping it again clears it); tapping the title opens Insights.
 */
@Composable
fun DayStrip(
    totals: Map<String, Int>,
    today: LocalDate,
    selectedDate: LocalDate?,
    currentStreak: Int,
    goalMet: Map<LocalDate, Boolean> = emptyMap(),
    onDayClick: (LocalDate) -> Unit,
    onOpenInsights: () -> Unit
) = com.oblutack.timenote.ui.components.LimitFontScale(max = 1.15f) {
    DayStripContent(totals, today, selectedDate, currentStreak, goalMet, onDayClick, onOpenInsights)
}

@Composable
private fun DayStripContent(
    totals: Map<String, Int>,
    today: LocalDate,
    selectedDate: LocalDate?,
    currentStreak: Int,
    goalMet: Map<LocalDate, Boolean> = emptyMap(),
    onDayClick: (LocalDate) -> Unit,
    onOpenInsights: () -> Unit
) {
    val days = remember(today) { (DAYS_SHOWN - 1 downTo 0).map { today.minus(DatePeriod(days = it)) } }
    val limits = remember(totals) { intensityLimits(totals.values) }
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(TnShape.Card).background(SurfaceDark).padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(TnShape.Small).clickable(role = Role.Button, onClick = onOpenInsights),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("LAST 14 DAYS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (currentStreak > 0) "$currentStreak-day streak" else "Insights", color = TextSecondary, fontSize = TnType.Caption)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            days.forEach { day ->
                val level = intensityLevel(totals[day.toString()] ?: 0, limits)
                val selected = day == selectedDate
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(WEEKDAY_LETTERS[day.dayOfWeek.isoDayNumber - 1], color = TextSecondary, fontSize = TnType.Micro)
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(TnShape.Small)
                            .background(if (level == 0) TnTheme.colors.surfaceRaised else DefaultAccentColor.copy(alpha = LEVEL_ALPHA[level - 1]))
                            .then(if (selected) Modifier.border(1.dp, TnTheme.colors.onBackground, TnShape.Small) else Modifier)
                            .semantics { contentDescription = dayDescription(day, totals[day.toString()] ?: 0); this.selected = selected }
                            .clickable(role = Role.Button) { onDayClick(day) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${day.dayOfMonth}",
                            color = if (level >= 3) TnTheme.colors.onAccent else if (day == today) DefaultAccentColor else TextPrimary,
                            fontSize = TnType.Micro,
                            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        if (goalMet[day] == true) {
                            Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).size(5.dp).clip(CircleShape).background(TnTheme.colors.success))
                        }
                    }
                }
            }
        }
    }
}

package com.oblutack.timenote.feature_history.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.core.humanDuration
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.ProjectStats
import com.oblutack.timenote.feature_history.domain.lastActivityText
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** The project part of a folder's screen: time this week and in total, and the last weeks as bars. */
@Composable
fun ProjectHeader(folder: ProjectFolder, stats: ProjectStats, today: LocalDate, zone: TimeZone) {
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

        if (stats.perWeek.any { it > 0 }) {
            Spacer(modifier = Modifier.height(16.dp))
            Text("LAST ${stats.perWeek.size} WEEKS", color = TextSecondary, fontSize = TnType.Caption, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(8.dp))
            WeekBars(stats.perWeek, folder)
        }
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

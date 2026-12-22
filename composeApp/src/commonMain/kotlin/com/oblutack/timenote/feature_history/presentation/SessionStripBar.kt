package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.semantics.Role
import com.oblutack.timenote.feature_history.domain.cardDuration
import com.oblutack.timenote.core.formatDuration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_timer.domain.SessionStrip
import com.oblutack.timenote.feature_timer.domain.StripKind
import com.oblutack.timenote.feature_timer.domain.StripMarker
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme

/**
 * The session drawn in time: work and breaks side by side in the order they happened, and a dot above the bar for each note.
 * Tapping a dot calls [onMarkerClick] with the timeline entry, so the screen can scroll to it.
 */
@Composable
fun SessionStripBar(
    strip: SessionStrip,
    markers: List<StripMarker>,
    workColor: Color,
    pauseColor: Color,
    onMarkerClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = strip.totalSeconds.coerceAtLeast(1).toFloat()
    val dotColor = TnTheme.colors.onBackground
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(if (markers.isEmpty()) 8.dp else 32.dp)) {
        val work = strip.segments.filter { it.kind == StripKind.WORK }.sumOf { it.seconds }
        val breaks = strip.segments.filter { it.kind == StripKind.BREAK }.sumOf { it.seconds }
        val summary = "Session: ${cardDuration(work)} of work" + if (breaks > 0) ", ${cardDuration(breaks)} of breaks" else ""
        Row(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(8.dp).clip(TnShape.Pill).semantics { contentDescription = summary }) {
            strip.segments.forEach { segment ->
                Box(
                    modifier = Modifier
                        .weight(segment.seconds.toFloat())
                        .fillMaxHeight()
                        .background(if (segment.kind == StripKind.WORK) workColor else pauseColor)
                )
            }
        }
        // each dot has a 24 dp touch area centred on its moment, kept inside the bar's ends
        markers.forEach { marker ->
            val centre = (maxWidth * (marker.atSeconds / total)).coerceIn(12.dp, maxWidth - 12.dp)
            Box(
                modifier = Modifier
                    .offset(x = centre - 12.dp, y = 0.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = (if (marker.isVoice) "Voice memo at " else "Note at ") + formatDuration(marker.atSeconds) }
                    .clickable(role = Role.Button, onClickLabel = "Go to this note") { onMarkerClick(marker.eventId) },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(if (marker.isVoice) 10.dp else 8.dp).clip(CircleShape).background(dotColor))
            }
        }
    }
}

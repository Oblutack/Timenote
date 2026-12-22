package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.unit.DpSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_timer.domain.PlaybackProgress
import com.oblutack.timenote.feature_timer.domain.formatClipTime
import com.oblutack.timenote.feature_timer.domain.formatPlaybackSpeed
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/** What the voice clip buttons need to show the loaded clip, its lengths and the speed. */
data class VoicePlaybackState(
    /** The clip that is loaded (playing or paused), if any. */
    val activePath: String? = null,
    val progress: PlaybackProgress = PlaybackProgress(),
    val speed: Float = 1f,
    /** Lengths of clips known so far, by stored reference. */
    val lengths: Map<String, Int> = emptyMap()
)

class VoicePlaybackActions(
    /** [fraction] 0..1 of the loaded clip. */
    val onSeek: (Float) -> Unit = {},
    val onCycleSpeed: () -> Unit = {},
    /** Asks for a clip's length so its button can show it. */
    val onNeedLength: (String) -> Unit = {}
)

/** "Voice Note 1 · 1:03" when the length is known. */
fun clipLabel(base: String, lengthMillis: Int?): String =
    if (lengthMillis == null || lengthMillis <= 0) base else "$base · ${formatClipTime(lengthMillis)}"

/** Under the clip that is loaded: the position, a scrubber and the speed (1x, 1.5x, 2x). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceClipControls(
    progress: PlaybackProgress,
    speed: Float,
    onSeek: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    // while a finger is on the scrubber it shows the finger, not the player
    var dragging by remember { mutableStateOf<Float?>(null) }
    val interaction = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors(
        thumbColor = DefaultAccentColor, activeTrackColor = DefaultAccentColor,
        inactiveTrackColor = TnTheme.colors.surfaceHigh
    )
    val shown = dragging ?: progress.fraction
    val position = if (dragging != null) (progress.durationMs * shown).toInt() else progress.positionMs
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatClipTime(position),
            color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.Caption,
            modifier = Modifier.width(44.dp)
        )
        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let(onSeek); dragging = null },
            modifier = Modifier.weight(1f).semantics { contentDescription = "Position in the voice note" },
            colors = colors,
            thumb = { SliderDefaults.Thumb(interactionSource = interaction, colors = colors, thumbSize = DpSize(14.dp, 14.dp)) },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state, colors = colors, modifier = Modifier.height(4.dp),
                    thumbTrackGapSize = 0.dp, trackInsideCornerSize = 2.dp, drawStopIndicator = null
                )
            }
        )
        Text(
            text = formatClipTime(progress.durationMs),
            color = TextSecondary, fontFamily = TnTheme.mono, fontSize = TnType.Caption,
            modifier = Modifier.width(44.dp)
        )
        Text(
            text = formatPlaybackSpeed(speed),
            color = DefaultAccentColor, fontSize = TnType.Caption, fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(TnShape.Pill)
                .background(SurfaceDark)
                .clickable(role = Role.Button, onClickLabel = "Change playback speed", onClick = onCycleSpeed)
                .semantics { contentDescription = "Playback speed ${formatPlaybackSpeed(speed)}" }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

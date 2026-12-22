package com.oblutack.timenote.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_history.domain.MAX_ENERGY
import com.oblutack.timenote.feature_history.domain.energyWord
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/**
 * "How is your energy?": five numbered buttons, 1 drained to 5 great. Tapping the chosen one again clears it.
 * The chosen level is named underneath. Used before a session starts and on the details of a finished one.
 */
@Composable
fun EnergyPicker(level: Int?, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            for (value in 1..MAX_ENERGY) {
                val selected = level == value
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(TnShape.Pill)
                        .semantics {
                            this.selected = selected
                            contentDescription = "Energy $value of $MAX_ENERGY, ${energyWord(value)}"
                        }
                        .background(if (selected) TnTheme.colors.accent else SurfaceDark)
                        .border(1.dp, if (selected) TnTheme.colors.accent else TextSecondary.copy(alpha = 0.3f), TnShape.Pill)
                        .clickable(role = Role.RadioButton) { onPick(value) }
                ) {
                    Text(
                        text = value.toString(),
                        color = if (selected) TnTheme.colors.onAccent else TextPrimary,
                        fontSize = TnType.BodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (level != null) energyWord(level) else "Tap one if you like",
            color = TextSecondary,
            fontSize = TnType.Caption
        )
    }
}

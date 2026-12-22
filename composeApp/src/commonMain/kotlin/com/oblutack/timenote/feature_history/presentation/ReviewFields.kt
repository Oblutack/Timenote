package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_history.domain.IntentionOutcome
import com.oblutack.timenote.feature_history.domain.MAX_RATING
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.Palette
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/**
 * How a session went, in the words of the person: did the intention happen, how it went (1 to 5), one line to remember.
 * Used by the summary when a session ends and by the details screen to add or change it later. Everything is optional and
 * nothing here saves by itself. With [editableIntention] the intention can be typed; without it, it is shown as it was set.
 */
@Composable
fun ReviewFields(
    intention: String,
    editableIntention: Boolean,
    onIntentionChange: (String) -> Unit,
    outcome: IntentionOutcome?,
    onOutcome: (IntentionOutcome) -> Unit,
    rating: Int?,
    onRating: (Int) -> Unit,
    reflection: String,
    onReflection: (String) -> Unit,
    fieldBackground: Color = BackgroundDark
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fieldBackground,
        unfocusedContainerColor = fieldBackground,
        focusedBorderColor = Color.Transparent,
        unfocusedBorderColor = Color.Transparent,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        if (editableIntention) {
            OutlinedTextField(
                value = intention,
                onValueChange = onIntentionChange,
                placeholder = { Text("Intention: what did you want to get done?", color = TextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = TnShape.Medium,
                colors = fieldColors
            )
            Spacer(Modifier.height(16.dp))
        }
        if (intention.isNotBlank()) {
            if (!editableIntention) {
                Text("Intention", color = TextSecondary, fontSize = TnType.Caption)
                Text(intention, color = TextPrimary, fontSize = TnType.BodyLarge)
                Spacer(Modifier.height(8.dp))
            }
            Text("Did you?", color = TextSecondary, fontSize = TnType.Caption)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntentionOutcome.entries.forEach { option ->
                    val selected = outcome == option
                    Text(
                        text = option.displayName,
                        color = if (selected) TnTheme.colors.onAccent else TextPrimary,
                        fontSize = TnType.Body,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(TnShape.Pill)
                            .semantics { this.selected = selected }
                            .background(if (selected) TnTheme.colors.accent else SurfaceDark)
                            .border(1.dp, if (selected) TnTheme.colors.accent else TextSecondary.copy(alpha = 0.3f), TnShape.Pill)
                            .clickable(role = Role.Button) { onOutcome(option) }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Text("How did it go?", color = TextSecondary, fontSize = TnType.Caption)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (star in 1..MAX_RATING) {
                val filled = (rating ?: 0) >= star
                Icon(
                    imageVector = if (filled) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "$star of $MAX_RATING",
                    tint = if (filled) Palette.Sand else TextSecondary,
                    modifier = Modifier.size(44.dp).clip(TnShape.Small).clickable(role = Role.RadioButton) { onRating(star) }.padding(8.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = reflection,
            onValueChange = onReflection,
            placeholder = { Text("One line to remember", color = TextSecondary) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = TnShape.Medium,
            colors = fieldColors
        )
    }
}

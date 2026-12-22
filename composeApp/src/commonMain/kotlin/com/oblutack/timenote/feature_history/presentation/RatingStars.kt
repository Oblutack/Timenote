package com.oblutack.timenote.feature_history.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.feature_history.domain.MAX_RATING
import com.oblutack.timenote.ui.theme.Palette
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnType

/** "How did it go?" as five stars: on the summary when a session ends, and on its details to add or change it later. */
@Composable
fun RatingStars(rating: Int?, onRating: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("How did it go?", color = TextSecondary, fontSize = TnType.Caption)
        Spacer(Modifier.height(6.dp))
        // the first star lines up with the label; its touch area reaches a little further left
        Row(modifier = Modifier.offset(x = (-8).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
    }
}

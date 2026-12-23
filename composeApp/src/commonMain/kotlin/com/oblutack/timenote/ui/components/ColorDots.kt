package com.oblutack.timenote.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.ui.theme.TagColorChoices
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.colorName

/** The colours to choose from for a tag, a folder or a note: the usual ones, then the person's own ([customColors]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDots(customColors: List<Long>, selected: Color, onPick: (Color) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        (TagColorChoices + customColors.map { Color(it.toULong()) }).forEach { color ->
            val chosen = color == selected
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(color, CircleShape)
                    .then(if (chosen) Modifier.border(2.dp, TnTheme.colors.onBackground, CircleShape) else Modifier)
                    .selectable(selected = chosen, role = Role.RadioButton) { onPick(color) }
                    .semantics { contentDescription = colorName(color) }
            )
        }
    }
}

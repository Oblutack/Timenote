package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.ui.theme.Palette
import com.oblutack.timenote.ui.theme.TnType

/** The fixed colour of each label: also the colour of the note's dot when no other colour was chosen. */
fun noteLabelColor(label: NoteLabel): Color = when (label) {
    NoteLabel.IDEA -> Palette.Cyan
    NoteLabel.BLOCKER -> Palette.Red
    NoteLabel.DONE -> Palette.Green
    NoteLabel.QUESTION -> Palette.Purple
}

fun noteLabelIcon(label: NoteLabel): ImageVector = when (label) {
    NoteLabel.IDEA -> Icons.Default.Lightbulb
    NoteLabel.BLOCKER -> Icons.Default.Block
    NoteLabel.DONE -> Icons.Default.CheckCircle
    NoteLabel.QUESTION -> Icons.Default.Help
}

/** The small "icon + name" line above a labelled note in a timeline. */
@Composable
fun NoteLabelTag(label: NoteLabel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(noteLabelIcon(label), contentDescription = null, tint = noteLabelColor(label), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label.displayName.uppercase(), color = noteLabelColor(label), fontSize = TnType.Caption, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    }
}

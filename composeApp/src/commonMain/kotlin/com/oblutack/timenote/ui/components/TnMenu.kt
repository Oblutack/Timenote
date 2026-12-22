package com.oblutack.timenote.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/** How strongly a menu entry is drawn: normal, quiet (an "empty" choice such as "No folder"), or red for something that deletes. */
enum class TnMenuTone { Normal, Quiet, Danger }

/**
 * The app's drop-down menu: rounded, on the raised surface with a thin outline (the app is flat, so no shadow), and wide enough
 * that short entries do not look cramped. Use [TnMenuItem] and [TnMenuDivider] inside.
 */
@Composable
fun TnDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 200.dp),
        shape = TnShape.Card,
        containerColor = TnTheme.colors.surfaceRaised,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, TnTheme.colors.onBackgroundMuted.copy(alpha = 0.18f)),
        content = content
    )
}

/**
 * One entry. [dotColor] puts a small colour dot in front (a folder or tag colour); [selected] puts a check mark at the end for the
 * choice that is on now.
 */
@Composable
fun TnMenuItem(
    text: String,
    onClick: () -> Unit,
    tone: TnMenuTone = TnMenuTone.Normal,
    dotColor: Color? = null,
    selected: Boolean = false
) {
    val color = when (tone) {
        TnMenuTone.Normal -> TnTheme.colors.onBackground
        TnMenuTone.Quiet -> TnTheme.colors.onBackgroundMuted
        TnMenuTone.Danger -> TnTheme.colors.danger
    }
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dotColor != null) {
                    Box(modifier = Modifier.size(10.dp).background(dotColor, CircleShape))
                    Spacer(modifier = Modifier.size(10.dp))
                }
                Text(text, color = color, fontSize = TnType.BodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                if (selected) {
                    Spacer(modifier = Modifier.size(12.dp))
                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = TnTheme.colors.accent, modifier = Modifier.size(18.dp))
                }
            }
        },
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 2.dp)
    )
}

/** A thin line between groups of entries, for example before the entry that deletes. */
@Composable
fun TnMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .height(1.dp)
            .background(TnTheme.colors.onBackgroundMuted.copy(alpha = 0.18f))
    )
}

package com.oblutack.timenote.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

/** The signs that stand for something in the app's texts, and the icon each is drawn as (a font would draw them differently on every phone). */
object Symbols {
    const val OPEN = '\u2610'
    const val DONE = '\u2611'
    const val STAR = '\u2605'
    const val STAR_EMPTY = '\u2606'
    const val BRANCH = '\u21B3'
    const val CONTINUES = '\u21BB'
}

private val SYMBOL_ICONS: Map<Char, ImageVector> = mapOf(
    Symbols.OPEN to Icons.Default.CheckBoxOutlineBlank,
    Symbols.DONE to Icons.Default.CheckBox,
    Symbols.STAR to Icons.Default.Star,
    Symbols.STAR_EMPTY to Icons.Default.StarBorder,
    Symbols.BRANCH to Icons.Default.SubdirectoryArrowRight,
    Symbols.CONTINUES to Icons.Default.Replay
)

/** What a screen reader says for a sign. */
private fun spoken(symbol: Char): String = when (symbol) {
    Symbols.OPEN -> "to do:"
    Symbols.DONE -> "done:"
    Symbols.STAR -> "star"
    Symbols.STAR_EMPTY -> "empty star"
    else -> ""
}

/** A text in which the signs of [Symbols] are drawn as the app's icons, in the colour of the text. */
@Composable
fun SymbolText(
    text: AnnotatedString,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val withIcons = remember(text) {
        if (text.none { it in SYMBOL_ICONS }) text else buildAnnotatedString {
            var from = 0
            text.forEachIndexed { index, char ->
                if (char in SYMBOL_ICONS) {
                    append(text.subSequence(from, index))
                    appendInlineContent(char.toString(), char.toString())
                    from = index + 1
                }
            }
            append(text.subSequence(from, text.length))
        }
    }
    val icons = remember(color) {
        SYMBOL_ICONS.entries.associate { (char, icon) ->
            char.toString() to InlineTextContent(Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)) {
                Icon(icon, contentDescription = spoken(char).ifEmpty { null }, tint = color, modifier = Modifier.fillMaxSize())
            }
        }
    }
    Text(
        text = withIcons, inlineContent = icons, color = color, fontSize = fontSize, fontWeight = fontWeight,
        maxLines = maxLines, overflow = overflow, modifier = modifier
    )
}

@Composable
fun SymbolText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis
) = SymbolText(AnnotatedString(text), color, fontSize, modifier, fontWeight, maxLines, overflow)

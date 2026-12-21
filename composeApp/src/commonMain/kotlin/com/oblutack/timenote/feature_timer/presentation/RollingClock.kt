package com.oblutack.timenote.feature_timer.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import com.oblutack.timenote.ui.theme.LocalPlatformTheme

/** How long a digit takes to roll over. */
const val DIGIT_ROLL_MILLIS = 260

/**
 * A clock whose digits roll: a digit that changes slides up and out while the new one comes in from below. The text is
 * one line that shrinks to fit the width (never wraps), like the plain clock it replaces. With animations turned off on the
 * phone the digits just change.
 */
@Composable
fun RollingClock(
    text: String,
    color: Color,
    fontFamily: FontFamily?,
    maxFontSize: TextUnit = 48.sp,
    minFontSize: TextUnit = 20.sp,
    modifier: Modifier = Modifier
) {
    val animationsOn = LocalPlatformTheme.current.animationsEnabled()
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val maxWidthPx = constraints.maxWidth.toFloat()
        val baseStyle = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Light, fontSize = maxFontSize)
        val fullWidth = remember(text.length, fontFamily, maxFontSize) {
            measurer.measure(text, baseStyle, softWrap = false, maxLines = 1).size.width.toFloat()
        }
        // one size for the whole clock, from the widest it can be at the biggest type
        val fitted = if (fullWidth <= 0f || fullWidth <= maxWidthPx) maxFontSize.value
            else (maxFontSize.value * maxWidthPx / fullWidth).coerceAtLeast(minFontSize.value)
        val style = baseStyle.copy(color = color, fontSize = fitted.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            text.forEach { ch ->
                if (!ch.isDigit() || !animationsOn) {
                    BasicText(ch.toString(), style = style, maxLines = 1, softWrap = false)
                } else {
                    // every digit sits in its own clipped slot, so a rolling digit never draws over its neighbours
                    AnimatedContent(
                        targetState = ch,
                        modifier = Modifier.clipToBounds(),
                        transitionSpec = {
                            (slideInVertically(tween(DIGIT_ROLL_MILLIS)) { it } + fadeIn(tween(DIGIT_ROLL_MILLIS))) togetherWith
                                (slideOutVertically(tween(DIGIT_ROLL_MILLIS)) { -it } + fadeOut(tween(DIGIT_ROLL_MILLIS)))
                        },
                        label = "clockDigit"
                    ) { digit -> BasicText(digit.toString(), style = style, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

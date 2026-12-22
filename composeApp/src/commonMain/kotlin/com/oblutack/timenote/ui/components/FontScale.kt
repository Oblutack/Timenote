package com.oblutack.timenote.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Text in tiny fixed cells (the days of a calendar) cannot grow with the phone's font size without being cut off. Inside this the
 * text grows with the setting only up to [max] times; everywhere else the app follows the setting fully.
 */
@Composable
fun LimitFontScale(max: Float = 1.3f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= max) content()
    else CompositionLocalProvider(LocalDensity provides Density(density.density, max)) { content() }
}

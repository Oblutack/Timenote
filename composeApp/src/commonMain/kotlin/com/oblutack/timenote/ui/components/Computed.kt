package com.oblutack.timenote.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A value worked out from [keys], for work too heavy for the main thread (filtering and sorting a long history).
 * The first value is worked out at once, so the screen is never empty; after a change of keys the new value is
 * worked out in the background and the last one stays on screen until it is ready.
 * [compute] must only read what it was given, and must not touch the screen.
 */
@Composable
fun <T> rememberComputed(vararg keys: Any?, compute: () -> T): T {
    var value by remember { mutableStateOf(compute()) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(*keys) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        value = withContext(Dispatchers.Default) { compute() }
    }
    return value
}

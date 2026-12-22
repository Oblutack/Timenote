package com.oblutack.timenote.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.oblutack.timenote.getCurrentTimeMillis
import kotlinx.coroutines.delay
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val CHECK_EVERY_MS = 30_000L

private fun currentDate(): LocalDate =
    Instant.fromEpochMilliseconds(getCurrentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** Today's date, also after midnight: a screen that stays open, or is opened again the next morning, moves on to the new day. */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(currentDate()) }
    LifecycleResumeEffect(Unit) {
        today = currentDate()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CHECK_EVERY_MS)
            today = currentDate()
        }
    }
    return today
}

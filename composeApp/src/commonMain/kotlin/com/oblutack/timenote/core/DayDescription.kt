package com.oblutack.timenote.core

import com.oblutack.timenote.feature_history.domain.cardDuration
import kotlinx.datetime.LocalDate

/** What a day cell in a calendar says aloud: "Tue 22 Dec, 1 h 10 min of work" or "Tue 22 Dec, no work". */
fun dayDescription(day: LocalDate, seconds: Int): String {
    val weekday = day.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    val month = day.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    val worked = if (seconds > 0) "${cardDuration(seconds)} of work" else "no work"
    return "$weekday ${day.dayOfMonth} $month, $worked"
}

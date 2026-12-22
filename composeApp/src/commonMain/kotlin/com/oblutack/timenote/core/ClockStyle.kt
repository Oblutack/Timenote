package com.oblutack.timenote.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How the phone writes the time of day. The platform sets it at the start and whenever the app comes back to the front. */
object ClockStyle {
    var is24Hour: Boolean by mutableStateOf(true)
}

/** A time of day, given in minutes after midnight, the way the phone writes it: "14:05" or "2:05 PM". */
fun clockText(minuteOfDay: Int, is24Hour: Boolean = ClockStyle.is24Hour): String {
    val hour = minuteOfDay / 60
    val minute = (minuteOfDay % 60).toString().padStart(2, '0')
    return if (is24Hour) "${hour.toString().padStart(2, '0')}:$minute" else "${twelve(hour)}:$minute ${meridiem(hour)}"
}

/** Only the hour, for a stepper: "14 h" or "2 PM". */
fun hourText(hour: Int, is24Hour: Boolean = ClockStyle.is24Hour): String =
    if (is24Hour) "${hour.toString().padStart(2, '0')} h" else "${twelve(hour)} ${meridiem(hour)}"

/** From one time to another: "18:40 – 19:28", "6:40 – 7:28 PM" (AM or PM once when both share it) or "11:20 AM – 12:10 PM". */
fun clockRange(startMinuteOfDay: Int, endMinuteOfDay: Int, sameDay: Boolean = true, is24Hour: Boolean = ClockStyle.is24Hour): String {
    val start = clockText(startMinuteOfDay, is24Hour)
    val end = clockText(endMinuteOfDay, is24Hour)
    val sharesHalf = !is24Hour && sameDay && meridiem(startMinuteOfDay / 60) == meridiem(endMinuteOfDay / 60)
    return (if (sharesHalf) start.dropLast(3) else start) + " – " + end + if (sameDay) "" else " (next day)"
}

private fun twelve(hour: Int): Int = if (hour % 12 == 0) 12 else hour % 12
private fun meridiem(hour: Int): String = if (hour >= 12) "PM" else "AM"

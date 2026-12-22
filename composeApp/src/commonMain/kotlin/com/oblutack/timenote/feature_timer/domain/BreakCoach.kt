package com.oblutack.timenote.feature_timer.domain

/** The shortest break, after short work. */
const val BREAK_SHORT_MINUTES = 5
const val BREAK_MEDIUM_MINUTES = 10
const val BREAK_LONG_MINUTES = 15

/**
 * How long the break should be, from the stretch of work before it: 5 minutes after less than 50, 10 after 50 to 89,
 * 15 after 90 minutes or more.
 */
fun breakTargetMinutes(workedMillis: Long): Int = when {
    workedMillis >= 90 * 60_000L -> BREAK_LONG_MINUTES
    workedMillis >= 50 * 60_000L -> BREAK_MEDIUM_MINUTES
    else -> BREAK_SHORT_MINUTES
}

/** Milliseconds left of the break; zero or less once it is over. */
fun breakRemainingMillis(targetMinutes: Int, breakMillis: Long): Long = targetMinutes * 60_000L - breakMillis

/** The line on the break screen: "3:41 left" while the break lasts, then the question. */
fun breakCoachLine(targetMinutes: Int, breakSeconds: Long): String {
    val left = targetMinutes * 60L - breakSeconds
    if (left <= 0L) return "Ready to resume?"
    return "${left / 60}:${(left % 60).toString().padStart(2, '0')} left"
}

/** Whether the break is over. */
fun breakIsOver(targetMinutes: Int, breakSeconds: Long): Boolean = breakSeconds >= targetMinutes * 60L

/** One plain suggestion for a break; they follow each other, so two breaks in a row are never the same. */
val BREAK_SUGGESTIONS = listOf(
    "Stand up and stretch",
    "Drink some water",
    "Look at something far away",
    "Take a few slow breaths",
    "Walk to another room",
    "Rest your eyes for a minute"
)

/** [breakNumber] counts from 1 (the first break of the session). */
fun breakSuggestion(breakNumber: Int): String = BREAK_SUGGESTIONS[(breakNumber - 1).mod(BREAK_SUGGESTIONS.size)]

/** The words of the notification when the break is over. */
fun breakEndText(targetMinutes: Int): String = "Your ${blockLength(targetMinutes)} break is over. Ready to resume?"

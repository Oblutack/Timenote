package com.oblutack.timenote.feature_timer.domain

/** The lengths offered as one tap under Start, in minutes. */
val FOCUS_BLOCK_PRESETS = listOf(25, 50, 90)

/** The longest block that can be typed in (12 hours); a longer one is a session without a target. */
const val MAX_FOCUS_BLOCK_MINUTES = 12 * 60

/** Cleans a typed length: whole minutes from 1 to [MAX_FOCUS_BLOCK_MINUTES], or null when it is not a usable length. */
fun cleanFocusBlockMinutes(minutes: Int?): Int? = minutes?.takeIf { it in 1..MAX_FOCUS_BLOCK_MINUTES }

/** How long until the block is full, counting only time worked (a break does not use the block up). Zero or less once reached. */
fun blockRemainingMillis(targetMinutes: Int, activeMillis: Long): Long = targetMinutes * 60_000L - activeMillis

/** How much of the block is done, from a small dot at the start up to 1 for a full ring (it stays full in overtime). */
fun blockFraction(targetMinutes: Int, activeSeconds: Long): Float {
    if (activeSeconds <= 0L) return 0.004f
    return (activeSeconds.toFloat() / (targetMinutes * 60f)).coerceIn(0.004f, 1f)
}

/** The line under the ring: "of 25 min" before the block is full, "+3:12 over" after. */
fun blockLabel(targetMinutes: Int, activeSeconds: Long): String {
    val over = activeSeconds - targetMinutes * 60L
    if (over < 0) return "of ${blockLength(targetMinutes)}"
    val m = over / 60
    val s = over % 60
    return "+$m:${s.toString().padStart(2, '0')} over"
}

/** "25 min", "1 h 30 min", "2 h". */
fun blockLength(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** The words of the notification when a block is full. */
fun blockEndText(targetMinutes: Int): String = "${blockLength(targetMinutes)} done. Keep going, or end the session when you are ready."

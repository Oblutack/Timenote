package com.oblutack.timenote.feature_timer.domain

/**
 * What the session notification shows. The clock in it ticks by itself (the phone counts from [clockBaseMillis]), so the
 * notification is only posted again when something else changes: a note, a pause, the block's progress.
 */
data class SessionNotification(
    val title: String,
    /** The second line: folder, notes so far and the focus block, e.g. "Thesis · 2 notes · 12/25 min". */
    val details: String,
    /** The clock counts up from here: the start of the session while it runs, the start of the break while paused. */
    val clockBaseMillis: Long,
    val isPaused: Boolean,
    /** The folder's colour (ARGB) tints the notification; null without a folder. */
    val accentArgb: Int?,
    /** 0 to 100 while a focus block is filling, null when there is none or it is full. */
    val blockPercent: Int?,
    /** Whether the title and details may show on a locked screen. Off: the lock screen only says a session is running. */
    val showOnLockScreen: Boolean,
    /** Work, breaks and notes for the Android 16 Live Update; null where that does not exist. */
    val strip: SessionStrip? = null,
) {
    /** The same notification regardless of the ticking clock: used to tell whether anything needs posting again. */
    fun withoutClock(): SessionNotification = copy(clockBaseMillis = 0L)
}

private const val UNTITLED = "Untitled session"

fun noteCountText(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "1 note"
    else -> "$count notes"
}

fun buildSessionNotification(
    title: String,
    folderName: String?,
    folderArgb: Int?,
    noteCount: Int,
    isPaused: Boolean,
    clockBaseMillis: Long,
    targetMinutes: Int?,
    blockReached: Boolean,
    activeSeconds: Long,
    showOnLockScreen: Boolean,
    strip: SessionStrip? = null,
): SessionNotification {
    val block = when {
        targetMinutes == null -> null
        blockReached -> "Block done · ${blockLength(targetMinutes)}"
        else -> "${activeSeconds / 60}/$targetMinutes min"
    }
    val details = listOfNotNull(
        if (isPaused) "On break" else null,
        folderName?.takeIf { it.isNotBlank() },
        noteCountText(noteCount),
        block,
    ).joinToString(" · ")
    val percent = if (targetMinutes != null && !blockReached) (blockFraction(targetMinutes, activeSeconds) * 100).toInt().coerceIn(0, 100) else null
    return SessionNotification(
        title = title.ifBlank { UNTITLED },
        details = details,
        clockBaseMillis = clockBaseMillis,
        isPaused = isPaused,
        accentArgb = folderArgb,
        blockPercent = percent,
        showOnLockScreen = showOnLockScreen,
        strip = strip,
    )
}

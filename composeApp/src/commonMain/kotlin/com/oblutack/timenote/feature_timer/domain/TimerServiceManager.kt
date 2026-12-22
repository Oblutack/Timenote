package com.oblutack.timenote.feature_timer.domain

interface TimerServiceManager {
    /** True on a phone that shows the session as a Live Update (Android 16 and later): the notification then carries the session strip. */
    val supportsLiveUpdate: Boolean get() = false

    fun startService()
    fun stopService()
    /** Shows or refreshes the session notification; its clock ticks natively, so this is only needed when something else changed. */
    fun updateNotification(notification: SessionNotification)

    /** Asks, [delayMillis] from now, whether the person is still working (replaces an earlier question). */
    fun scheduleForgottenCheck(delayMillis: Long)

    /** The session is over: no question is due any more, and one that is already showing is taken away. */
    fun cancelForgottenCheck()

    /**
     * Tells the person, [delayMillis] from now, that the focus block of [minutes] is full (replaces an earlier one). It works
     * while the phone sleeps, so the chime is not late.
     */
    fun scheduleBlockEnd(delayMillis: Long, title: String, minutes: Int)

    /** The block is no longer due (paused, ended, or its length changed). */
    fun cancelBlockEnd()

    /** The block is full right now: shows the notification at once and takes back the scheduled one. */
    fun announceBlockEnd(title: String, minutes: Int)

    /** Break coach: tells the person, [delayMillis] from now, that the break of [minutes] is over (replaces an earlier one). */
    fun scheduleBreakEnd(delayMillis: Long, title: String, minutes: Int) = Unit

    /** The break is no longer due (resumed, or the session ended); a notification already showing is taken away. */
    fun cancelBreakEnd() = Unit

    /** The break is over right now: shows the notification at once and takes back the scheduled one. */
    fun announceBreakEnd(title: String, minutes: Int) = Unit

    /** The session was ended from the notification and saved: shows "Saved" with an Undo button for a few seconds. */
    fun offerEndUndo(title: String, activeText: String) = Unit

    /** The Undo is no longer offered (used, or a new session started). */
    fun cancelEndUndo() = Unit
}

/** Actions the user can trigger from the timer notification buttons. */
sealed interface TimerServiceCommand {
    data object PAUSE : TimerServiceCommand
    data object RESUME : TimerServiceCommand
    data object END : TimerServiceCommand
    /** The Undo button shown for a few seconds after End from the notification: the saved session comes back as a running one. */
    data object UNDO_END : TimerServiceCommand
    /** A note typed into the notification's reply field. */
    data class AddNote(val text: String) : TimerServiceCommand
}

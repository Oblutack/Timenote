package com.oblutack.timenote.feature_timer.domain

interface TimerServiceManager {
    fun startService()
    fun stopService()
    // baseMillis lets the OS tick the notification chronometer natively
    fun updateNotification(title: String, timeText: String, baseMillis: Long, isPaused: Boolean)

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
}

/** Actions the user can trigger from the timer notification buttons. */
enum class TimerServiceCommand { PAUSE, RESUME, END }

package com.oblutack.timenote.core

import androidx.compose.runtime.staticCompositionLocalOf

/** How long the app may be out of sight before the lock asks again. */
const val APP_LOCK_GRACE_MILLIS = 60_000L

/**
 * Whether the person must unlock again: the app was left [graceMillis] or more ago, or the time of leaving is not known,
 * or the clock went backwards (then the gap cannot be trusted).
 */
fun relockDue(leftAtMillis: Long?, nowMillis: Long, graceMillis: Long = APP_LOCK_GRACE_MILLIS): Boolean =
    leftAtMillis == null || nowMillis < leftAtMillis || nowMillis - leftAtMillis >= graceMillis

/** What the phone does for the app lock: its fingerprint, face, PIN, pattern or password. */
interface AppLocker {
    /** Whether the phone has a screen lock (or a fingerprint or face) to unlock with. Without one the lock cannot work. */
    fun isAvailable(): Boolean

    /** Asks the person to unlock with the phone's own screen; [onResult] is true only when they did. */
    fun authenticate(title: String, onResult: (Boolean) -> Unit)
}

/** Where the platform gave none: the lock cannot be used. */
object NoAppLocker : AppLocker {
    override fun isAvailable(): Boolean = false

    override fun authenticate(title: String, onResult: (Boolean) -> Unit) = onResult(false)
}

val LocalAppLocker = staticCompositionLocalOf<AppLocker> { NoAppLocker }

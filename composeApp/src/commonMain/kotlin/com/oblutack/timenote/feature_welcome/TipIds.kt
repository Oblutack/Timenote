package com.oblutack.timenote.feature_welcome

/** The one-time tips. Each is shown once, the first time its feature is on screen, and not again after "Got it". */
object TipIds {
    /** On a session's timeline: the + beside a note that branches a new session from it. Part of the app before 1.2. */
    const val BRANCH = "branch"
    /** On the History list: swipe to pin, long-press to select several. New in 1.2. */
    const val SELECT = "select"

    /** Tips about things people who update the app already know: they are not shown to them. */
    val knownToExistingUsers = listOf(BRANCH)
}

package com.oblutack.timenote.core

/** What the app is asked to open when the idle Quick Settings tile is tapped: the timer, and a session starts (see App.kt). */
const val START_SESSION_ROUTE = "start_session"

enum class TileMode { IDLE, RUNNING, ON_BREAK }

/** What the Quick Settings tile shows and does. */
data class TileView(val mode: TileMode, val subtitle: String)

/**
 * The tile: "Start" while idle, the session's name while it runs, "On a break" and the name while paused.
 * [title] is the session's title as shown in the notification (already "Untitled session" when empty).
 */
fun tileView(running: Boolean, paused: Boolean, title: String?): TileView {
    val name = title?.trim().orEmpty()
    return when {
        !running && !paused -> TileView(TileMode.IDLE, "Start")
        paused -> TileView(TileMode.ON_BREAK, if (name.isEmpty()) "On a break" else "On a break · $name")
        else -> TileView(TileMode.RUNNING, name.ifEmpty { "Running" })
    }
}

private const val CONTINUE_PREFIX = "continue_session:"

/** What the app is asked to open for the "Continue ..." shortcut of the launcher icon: the timer, continuing session [id]. */
fun continueSessionRoute(id: String): String = CONTINUE_PREFIX + id

/** The session id inside a continue route, or null when [route] is something else. */
fun continuedSessionId(route: String?): String? =
    route?.takeIf { it.startsWith(CONTINUE_PREFIX) }?.removePrefix(CONTINUE_PREFIX)?.takeIf { it.isNotBlank() }

/** The label of the launcher shortcut for continuing [title]; long titles are cut so the launcher does not. */
fun continueShortcutLabel(title: String, maxLength: Int = 25): String {
    val full = "Continue: ${title.trim()}"
    return if (full.length <= maxLength) full else full.take(maxLength - 1).trimEnd() + "…"
}

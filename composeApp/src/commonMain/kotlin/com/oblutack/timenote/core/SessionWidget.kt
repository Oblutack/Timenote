package com.oblutack.timenote.core

enum class WidgetMode { IDLE, RUNNING, ON_BREAK }

/**
 * What the home-screen Session widget shows. [clockVisible] is false while idle; the clock itself ticks on the phone's own
 * chronometer, so the widget is only redrawn when the session starts, pauses, resumes, ends or changes.
 */
data class WidgetView(
    val mode: WidgetMode,
    /** The small line above the title: "READY", "FOCUS" or "ON A BREAK". */
    val label: String,
    /** The session's name; while idle, the last session offered for continuing, or a hint. */
    val title: String,
    /** The main button: Start, Pause or Resume. */
    val primary: String,
    val clockVisible: Boolean,
    /** The second button ("+ Note") is only there while a session exists. */
    val noteVisible: Boolean,
)

/**
 * The widget in each state. [title] is the session's name as shown in the notification ("Untitled session" when empty);
 * [lastTitle] is the most recent saved session, shown while idle.
 */
fun widgetView(running: Boolean, paused: Boolean, title: String?, lastTitle: String?): WidgetView {
    val name = title?.trim().orEmpty()
    return when {
        !running && !paused -> {
            val last = lastTitle?.trim().orEmpty()
            WidgetView(WidgetMode.IDLE, "READY", if (last.isEmpty()) "Start a session" else "Last: $last", "Start", clockVisible = false, noteVisible = false)
        }
        paused -> WidgetView(WidgetMode.ON_BREAK, "ON A BREAK", name.ifEmpty { "Untitled session" }, "Resume", clockVisible = true, noteVisible = true)
        else -> WidgetView(WidgetMode.RUNNING, "FOCUS", name.ifEmpty { "Untitled session" }, "Pause", clockVisible = true, noteVisible = true)
    }
}

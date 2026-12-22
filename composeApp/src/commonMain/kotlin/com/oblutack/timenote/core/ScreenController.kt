package com.oblutack.timenote.core

import androidx.compose.runtime.staticCompositionLocalOf

/** What the platform does to the screen itself while Desk mode is open. */
interface ScreenController {
    /** On: the screen stays awake, turns to landscape and is dimmed. Off: all of that is undone. */
    fun setDeskMode(on: Boolean)
}

/** Used where the platform has not provided a controller: Desk mode then only changes what is drawn. */
object NoScreenController : ScreenController {
    override fun setDeskMode(on: Boolean) = Unit
}

val LocalScreenController = staticCompositionLocalOf<ScreenController> { NoScreenController }

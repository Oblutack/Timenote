package com.oblutack.timenote.core

import androidx.compose.runtime.staticCompositionLocalOf

/** Lets the person pick a text file (the phone's file picker) and hands over what is in it, or null when it could not be read. The platform provides it. */
interface FileOpener {
    fun openText(onText: (String?) -> Unit)
}

/** Used where the platform has not provided one: opening does nothing instead of crashing. */
object NoFileOpener : FileOpener {
    override fun openText(onText: (String?) -> Unit) = Unit
}

val LocalFileOpener = staticCompositionLocalOf<FileOpener> { NoFileOpener }

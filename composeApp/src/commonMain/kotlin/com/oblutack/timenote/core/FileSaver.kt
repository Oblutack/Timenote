package com.oblutack.timenote.core

import androidx.compose.runtime.staticCompositionLocalOf

/** Lets the person choose where a text file is saved (the phone's file picker), then writes it there. The platform provides it. */
interface FileSaver {
    fun save(suggestedName: String, mimeType: String, content: String)
}

/** Used where the platform has not provided one: saving does nothing instead of crashing. */
object NoFileSaver : FileSaver {
    override fun save(suggestedName: String, mimeType: String, content: String) = Unit
}

val LocalFileSaver = staticCompositionLocalOf<FileSaver> { NoFileSaver }

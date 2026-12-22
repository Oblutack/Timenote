package com.oblutack.timenote.feature_history.presentation

import androidx.compose.runtime.staticCompositionLocalOf
import com.oblutack.timenote.feature_history.domain.SessionCard

/** The colours of the picture, as ARGB numbers, taken from the theme that is on screen. */
data class CardStyle(
    val background: Int,
    val text: Int,
    val textMuted: Int,
    val work: Int,
    val pause: Int,
    val accent: Int
)

/** Draws a session card as a picture and hands it to the phone's share sheet. The platform provides it. */
interface CardSharer {
    fun share(title: String, card: SessionCard, style: CardStyle)
}

/** Used where the platform has not provided one: sharing a picture does nothing instead of crashing. */
object NoCardSharer : CardSharer {
    override fun share(title: String, card: SessionCard, style: CardStyle) = Unit
}

val LocalCardSharer = staticCompositionLocalOf<CardSharer> { NoCardSharer }

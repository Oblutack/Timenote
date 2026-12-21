package com.oblutack.timenote.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Set by the app's navigation: lets a piece of one screen fly to the same piece on the next. Null when there is no navigation (previews, tests). */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The scope of the screen being shown or hidden by the navigation (null outside it). */
val LocalScreenVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The name two screens share for one session's title, so it glides from the list row to the details header. */
fun sessionTitleKey(sessionId: String): String = "session-title-$sessionId"

/**
 * Marks this as the same thing as the element with [key] on the screen being navigated to or from; the two glide into
 * each other while the screens change. Without navigation around it (or on a screen that is not animating) it does nothing.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedAcrossScreens(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = LocalScreenVisibilityScope.current ?: return this
    return with(shared) { this@sharedAcrossScreens.sharedBounds(rememberSharedContentState(key = key), animatedVisibilityScope = visibility) }
}

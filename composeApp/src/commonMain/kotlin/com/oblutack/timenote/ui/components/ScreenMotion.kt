package com.oblutack.timenote.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

/** The two main tabs: the Timer (its route carries optional arguments) and History. */
internal fun isTabRoute(route: String?): Boolean = route != null && (route.startsWith("timer") || route == "history")

/**
 * How screens move. Switching between the two tabs is a quick cross-fade. Going deeper (a session's details, Settings, the
 * graph, a folder) slides the new screen in from the side while the old one eases back a little; going back reverses it.
 * With animations turned off on the phone, screens simply change.
 */
class ScreenMotion(private val animationsOn: Boolean) {
    private val slideMillis = 300
    private val fadeMillis = 180

    private fun betweenTabs(from: String?, to: String?) = isTabRoute(from) && isTabRoute(to)

    fun enter(from: String?, to: String?): EnterTransition = when {
        !animationsOn -> EnterTransition.None
        betweenTabs(from, to) -> fadeIn(tween(fadeMillis, delayMillis = 60))
        else -> slideInHorizontally(tween(slideMillis, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(fadeMillis))
    }

    fun exit(from: String?, to: String?): ExitTransition = when {
        !animationsOn -> ExitTransition.None
        betweenTabs(from, to) -> fadeOut(tween(fadeMillis))
        else -> slideOutHorizontally(tween(slideMillis, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(slideMillis))
    }

    fun popEnter(from: String?, to: String?): EnterTransition = when {
        !animationsOn -> EnterTransition.None
        betweenTabs(from, to) -> fadeIn(tween(fadeMillis, delayMillis = 60))
        else -> slideInHorizontally(tween(slideMillis, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(slideMillis))
    }

    fun popExit(from: String?, to: String?): ExitTransition = when {
        !animationsOn -> ExitTransition.None
        betweenTabs(from, to) -> fadeOut(tween(fadeMillis))
        else -> slideOutHorizontally(tween(slideMillis, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(fadeMillis))
    }
}

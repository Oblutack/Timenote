package com.oblutack.timenote

/**
 * The request codes of everything that opens the app from outside: notifications, widgets and the tile.
 *
 * Android tells two such intents apart by this number only, not by the page they ask for. With the same number the newer one
 * replaces the older one's page: the backup reminder would open the timer, a streak reminder would start a session. So every
 * place has its own number, and they all stand here.
 */
internal object OpenCodes {
    const val TIMER_NOTIFICATION = 0
    const val BLOCK_END = 1
    const val SESSION_SAVED = 2
    const val TILE = 3
    const val BACKUP_REMINDER = 4
    const val STILL_WORKING = 5

    const val SESSION_WIDGET = 10
    /** Start, and the two after it (Pause, Resume). */
    const val SESSION_WIDGET_BUTTON = 11
    const val SESSION_WIDGET_LAST = 14

    /** Start, and the two after it (Pause, Resume). */
    const val TODAY_WIDGET_BUTTON = 20
    const val TODAY_WIDGET = 24
    const val WEEK_WIDGET = 26

    /** One per kind of reminder. */
    const val REMINDER = 40
    const val REMINDER_START = 50

    /** One per day of the week widget's grid. */
    const val WEEK_WIDGET_DAY = 100
    /** One per template button; the tenth is the empty widget. */
    const val TEMPLATES_BAR = 210
    const val TEMPLATES = 220
    /** Two per placed Project widget, from here up. */
    const val PROJECT_WIDGET = 1000
}

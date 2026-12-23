package com.oblutack.timenote

import com.oblutack.timenote.core.ReminderKind
import kotlin.test.Test
import kotlin.test.assertEquals

class OpenCodesTest {
    /** Two places with the same number would open each other's page. */
    @Test
    fun everyPlaceThatOpensTheAppHasItsOwnNumber() {
        val codes = listOf(
            OpenCodes.TIMER_NOTIFICATION, OpenCodes.BLOCK_END, OpenCodes.SESSION_SAVED, OpenCodes.TILE, OpenCodes.BACKUP_REMINDER,
            OpenCodes.STILL_WORKING, OpenCodes.SESSION_WIDGET, OpenCodes.SESSION_WIDGET_LAST, OpenCodes.TODAY_WIDGET,
            OpenCodes.WEEK_WIDGET, OpenCodes.REMINDER_START
        ) + (0..2).map { OpenCodes.SESSION_WIDGET_BUTTON + it } +
            (0..2).map { OpenCodes.TODAY_WIDGET_BUTTON + it } +
            ReminderKind.entries.map { OpenCodes.REMINDER + it.ordinal } +
            (0 until 8 * 7).map { OpenCodes.WEEK_WIDGET_DAY + it } +
            (0..9).map { OpenCodes.TEMPLATES_BAR + it } +
            (0..9).map { OpenCodes.TEMPLATES + it } +
            (0..200).map { OpenCodes.PROJECT_WIDGET + it }
        assertEquals(codes.size, codes.toSet().size, "used twice: ${codes.groupBy { it }.filter { it.value.size > 1 }.keys}")
    }
}

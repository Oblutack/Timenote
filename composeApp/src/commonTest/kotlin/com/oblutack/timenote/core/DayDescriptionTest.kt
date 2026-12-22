package com.oblutack.timenote.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DayDescriptionTest {
    @Test fun saysTheDateAndTheWork() {
        assertEquals("Tue 22 Dec, 1 h 10 min of work", dayDescription(LocalDate(2026, 12, 22), 4200))
        assertEquals("Tue 22 Dec, no work", dayDescription(LocalDate(2026, 12, 22), 0))
    }
}

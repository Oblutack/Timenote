package com.oblutack.timenote.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    @Test fun aQuickLookAwayDoesNotLockAgain() {
        assertFalse(relockDue(leftAtMillis = 1_000, nowMillis = 30_000))
        assertFalse(relockDue(leftAtMillis = 1_000, nowMillis = 1_000 + APP_LOCK_GRACE_MILLIS - 1))
    }

    @Test fun aMinuteAwayLocksAgain() {
        assertTrue(relockDue(leftAtMillis = 1_000, nowMillis = 1_000 + APP_LOCK_GRACE_MILLIS))
        assertTrue(relockDue(leftAtMillis = 1_000, nowMillis = 10 * 60_000))
    }

    @Test fun anUnknownLeavingTimeLocks() {
        assertTrue(relockDue(leftAtMillis = null, nowMillis = 5_000))
    }

    @Test fun aClockSetBackLocks() {
        assertTrue(relockDue(leftAtMillis = 50_000, nowMillis = 10_000))
    }

    @Test fun withoutAScreenLockTheLockCannotBeUsed() {
        assertFalse(NoAppLocker.isAvailable())
        var result: Boolean? = null
        NoAppLocker.authenticate("x") { result = it }
        assertFalse(result == true)
    }
}

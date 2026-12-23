package com.oblutack.timenote.core

import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.testutil.FakeDataStore
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.testutil.runAppTest
import com.oblutack.timenote.testutil.testNote
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val DAY = 24L * 60 * 60 * 1000
private const val NOW = 1_800_000_000_000L

class ReminderCheckTest {
    /** A streak at risk is worth a reminder, but not to someone who is working right now. */
    @Test fun theStreakReminderIsSilentWhileASessionRuns() = runAppTest {
        val dao = FakeTimenoteDao()
        val sessions = SessionRepository(dao, backgroundScope, FakeDefaultTagsState(seeded = true), FakeDeviceId(), now = { NOW })
        val settings = SettingsRepository(FakeDataStore())
        val check = ReminderCheck(dao, settings)
        settings.updateReminders { it.copy(streakOn = true) }
        sessions.saveTimenote(testNote("yesterday", createdAt = NOW - DAY).copy(activeSeconds = 1800))
        assertNotNull(check.textIfDue(ReminderKind.STREAK, NOW, NOW, TimeZone.UTC))

        settings.saveActiveSession("{}")
        assertNull(check.textIfDue(ReminderKind.STREAK, NOW, NOW, TimeZone.UTC))

        settings.saveActiveSession(null)
        assertNotNull(check.textIfDue(ReminderKind.STREAK, NOW, NOW, TimeZone.UTC))
    }
}

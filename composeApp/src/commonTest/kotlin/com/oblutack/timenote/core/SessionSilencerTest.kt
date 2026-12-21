package com.oblutack.timenote.core

import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.testutil.FakeDataStore
import com.oblutack.timenote.testutil.FakeDoNotDisturb
import com.oblutack.timenote.testutil.runAppTest
import kotlinx.coroutines.flow.first
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionSilencerTest {
    private class Env {
        val settings = SettingsRepository(FakeDataStore())
        val dnd = FakeDoNotDisturb()
        val silencer = SessionSilencer(dnd, settings)
        suspend fun markedByUs() = settings.dndSetBySessionFlow.first()
    }

    @Test fun itDoesNothingUntilThePersonTurnsItOn() = runAppTest {
        val env = Env()
        env.silencer.silence()
        assertEquals(DndLevel.Off, env.dnd.current)
        assertTrue(env.dnd.changes.isEmpty())
        assertFalse(env.markedByUs())
    }

    @Test fun whenTurnedOnItSilencesWithPriorityAndRestoresAtTheEnd() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)

        env.silencer.silence()
        assertEquals(DndLevel.Priority, env.dnd.current, "priority only: alarms and the person's starred contacts still come through")
        assertTrue(env.markedByUs())

        env.silencer.restore()
        assertEquals(DndLevel.Off, env.dnd.current)
        assertFalse(env.markedByUs())
    }

    @Test fun withoutTheSystemAccessNothingHappens() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)
        env.dnd.granted = false
        env.silencer.silence()
        assertEquals(DndLevel.Off, env.dnd.current)
        assertFalse(env.markedByUs(), "nothing was changed, so nothing is to be restored")
    }

    @Test fun doNotDisturbThePersonHasOnAlreadyIsLeftAloneAndNeverSwitchedOff() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)
        env.dnd.current = DndLevel.Priority // the person's own, say a bedtime schedule

        env.silencer.silence()
        env.silencer.restore()

        assertEquals(DndLevel.Priority, env.dnd.current)
        assertTrue(env.dnd.changes.isEmpty())
    }

    @Test fun strictDoNotDisturbIsLeftAloneToo() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)
        env.dnd.current = DndLevel.Strict
        env.silencer.silence()
        env.silencer.restore()
        assertEquals(DndLevel.Strict, env.dnd.current)
    }

    @Test fun ifThePersonChangedItDuringTheSessionItStaysAsTheyLeftIt() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)
        env.silencer.silence()
        env.dnd.current = DndLevel.Strict // the person chose alarms only meanwhile

        env.silencer.restore()

        assertEquals(DndLevel.Strict, env.dnd.current)
        assertFalse(env.markedByUs(), "and the marker is cleared so it is not touched later either")
    }

    @Test fun silencingTwiceChangesItOnce() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)
        env.silencer.silence()
        env.silencer.silence()
        assertEquals(listOf(DndLevel.Priority), env.dnd.changes)
    }

    @Test fun restoringWhenNothingWasSilencedChangesNothing() = runAppTest {
        val env = Env()
        env.dnd.current = DndLevel.Priority
        env.silencer.restore()
        assertTrue(env.dnd.changes.isEmpty())
        assertEquals(DndLevel.Priority, env.dnd.current)
    }

    @Test fun switchingTheSettingOffDuringASessionStillRestoresAtTheEnd() = runAppTest {
        val env = Env()
        env.settings.setSilenceDuringSessions(true)
        env.silencer.silence()
        env.settings.setSilenceDuringSessions(false)
        env.silencer.restore()
        assertEquals(DndLevel.Off, env.dnd.current)
    }

    @Test fun theHintExplainsAMissingAccess() {
        assertTrue("Needs Do Not Disturb access" in com.oblutack.timenote.feature_settings.presentation.silenceSessionsHint(true, false))
        assertTrue("Needs" !in com.oblutack.timenote.feature_settings.presentation.silenceSessionsHint(true, true))
        assertTrue("Needs" !in com.oblutack.timenote.feature_settings.presentation.silenceSessionsHint(false, false))
    }
}

package com.oblutack.timenote.data

import com.oblutack.timenote.feature_history.domain.HistoryDensity
import com.oblutack.timenote.ui.theme.ThemeMode
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.feature_welcome.TipIds
import com.oblutack.timenote.testutil.FakeDataStore
import com.oblutack.timenote.testutil.runAppTest
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsRepositoryTest {
    private fun newRepository() = SettingsRepository(FakeDataStore())

    @Test fun defaultsAreAllEnabled() = runAppTest {
        val repo = newRepository()
        assertEquals(true, repo.enableBackgroundBlurFlow.first())
        assertEquals(true, repo.enableHapticsFlow.first())
        assertEquals(true, repo.useMonochromeNodesFlow.first())
        assertEquals(emptyList(), repo.customColorsFlow.first())
        assertNull(repo.activeSessionBackupFlow.first())
    }

    @Test fun theLockScreenHidesTheSessionUntilThePersonSaysOtherwise() = runAppTest {
        val repo = newRepository()
        assertEquals(false, repo.showSessionOnLockScreenFlow.first())
        repo.setShowSessionOnLockScreen(true)
        assertEquals(true, repo.showSessionOnLockScreenFlow.first())
    }

    @Test fun noThemeIsStoredUntilTheFirstRun() = runAppTest {
        assertNull(newRepository().themeModeFlow.first())
    }

    @Test fun peopleWhoAlreadyUseTheAppKeepTheDarkThemeAndNewOnesFollowThePhone() = runAppTest {
        val existing = newRepository().also { it.ensureThemeDefault(existingUser = true) }
        assertEquals(ThemeMode.Dark, existing.themeModeFlow.first())
        val fresh = newRepository().also { it.ensureThemeDefault(existingUser = false) }
        assertEquals(ThemeMode.System, fresh.themeModeFlow.first())
    }

    @Test fun theDefaultNeverOverwritesAChoice() = runAppTest {
        val repo = newRepository()
        repo.setThemeMode(ThemeMode.Light)
        repo.ensureThemeDefault(existingUser = true)
        assertEquals(ThemeMode.Light, repo.themeModeFlow.first())
        repo.setDynamicColors(true)
        assertEquals(true, repo.dynamicColorsFlow.first())
    }

    @Test fun theHistoryListIsCompactUntilTheCardsAreChosen() = runAppTest {
        val repo = newRepository()
        assertEquals(HistoryDensity.Compact, repo.historyDensityFlow.first())
        repo.setHistoryDensity(HistoryDensity.Comfortable)
        assertEquals(HistoryDensity.Comfortable, repo.historyDensityFlow.first())
        repo.setHistoryDensity(HistoryDensity.Compact)
        assertEquals(HistoryDensity.Compact, repo.historyDensityFlow.first())
    }

    @Test fun phoneColoursAreOffByDefault() = runAppTest {
        assertEquals(false, newRepository().dynamicColorsFlow.first())
    }

    @Test fun togglesPersist() = runAppTest {
        val repo = newRepository()
        repo.setBackgroundBlur(false)
        repo.setHaptics(false)
        repo.setMonochromeNodes(false)
        assertEquals(false, repo.enableBackgroundBlurFlow.first())
        assertEquals(false, repo.enableHapticsFlow.first())
        assertEquals(false, repo.useMonochromeNodesFlow.first())
    }

    @Test fun customColorsAreStoredWithoutDuplicates() = runAppTest {
        val repo = newRepository()
        repo.addCustomColor(111L)
        repo.addCustomColor(222L)
        repo.addCustomColor(111L)
        assertEquals(listOf(111L, 222L), repo.customColorsFlow.first())
    }

    @Test fun customColorCanBeRemoved() = runAppTest {
        val repo = newRepository()
        repo.addCustomColor(111L)
        repo.addCustomColor(222L)
        repo.removeCustomColor(111L)
        assertEquals(listOf(222L), repo.customColorsFlow.first())
        repo.removeCustomColor(222L)
        assertEquals(emptyList(), repo.customColorsFlow.first())
    }

    @Test fun sessionBackupCanBeSavedAndCleared() = runAppTest {
        val repo = newRepository()
        // only the backup of the session that was saved goes, not the one of a session started since
        repo.saveActiveSession("""{"startTimeMillis":5}""")
        repo.clearActiveSession(4)
        assertEquals("""{"startTimeMillis":5}""", repo.activeSessionBackupFlow.first())
        repo.clearActiveSession(5)
        assertNull(repo.activeSessionBackupFlow.first())

        repo.saveActiveSession("""{"x":1}""")
        assertEquals("""{"x":1}""", repo.activeSessionBackupFlow.first())
        repo.saveActiveSession(null)
        assertNull(repo.activeSessionBackupFlow.first())
    }

    @Test fun voiceMemosUploadOnWifiOnlyUnlessTheUserChangesIt() = runAppTest {
        val repo = newRepository()
        assertEquals(true, repo.voiceWifiOnly(), "on by default")
        repo.setVoiceWifiOnly(false)
        assertEquals(false, repo.voiceWifiOnly())
        repo.setVoiceWifiOnly(true)
        assertEquals(true, repo.voiceWifiOnlyFlow.first())
    }

    @Test fun theSyncCheckpointAndLinkedAccountPersist() = runAppTest {
        val repo = newRepository()
        assertNull(repo.pageToken()); assertNull(repo.linkedAccount())
        repo.savePageToken("42"); repo.saveLinkedAccount("acct-1")
        assertEquals("42", repo.pageToken()); assertEquals("acct-1", repo.linkedAccount())
        repo.savePageToken(null); repo.saveLinkedAccount(null)
        assertNull(repo.pageToken()); assertNull(repo.linkedAccount())
    }

    // --- First run: welcome screens and tips ---

    @Test fun nothingIsDecidedUntilTheFirstRunOfThisVersion() = runAppTest {
        val repo = newRepository()
        assertNull(repo.welcomeSeenFlow.first())
        assertEquals(emptySet(), repo.seenTipsFlow.first())
    }

    @Test fun aNewInstallationSeesTheWelcomeAndEveryTip() = runAppTest {
        val repo = newRepository().also { it.ensureWelcomeDefault(existingUser = false) }
        assertEquals(false, repo.welcomeSeenFlow.first())
        assertEquals(emptySet(), repo.seenTipsFlow.first())
    }

    @Test fun peopleWhoUpdateSkipTheWelcomeAndTheTipsAboutWhatTheyAlreadyKnow() = runAppTest {
        val repo = newRepository().also { it.ensureWelcomeDefault(existingUser = true) }
        assertEquals(true, repo.welcomeSeenFlow.first())
        val seen = repo.seenTipsFlow.first()
        assertEquals(setOf(TipIds.BRANCH), seen)
        assertEquals(false, TipIds.SELECT in seen, "the swipe and select tip is about something new")
    }

    @Test fun theFirstRunDefaultNeverOverwritesWhatWasDecided() = runAppTest {
        val repo = newRepository()
        repo.ensureWelcomeDefault(existingUser = false)
        repo.setWelcomeSeen(true)
        repo.ensureWelcomeDefault(existingUser = false)
        assertEquals(true, repo.welcomeSeenFlow.first())
        // and a replay from Help shows it once more
        repo.setWelcomeSeen(false)
        repo.ensureWelcomeDefault(existingUser = true)
        assertEquals(false, repo.welcomeSeenFlow.first())
    }

    @Test fun aTipOnceDismissedStaysGoneUntilTheTipsAreReset() = runAppTest {
        val repo = newRepository().also { it.ensureWelcomeDefault(existingUser = false) }
        repo.markTipSeen(TipIds.SELECT)
        repo.markTipSeen(TipIds.SELECT)
        repo.markTipSeen(TipIds.BRANCH)
        assertEquals(setOf(TipIds.SELECT, TipIds.BRANCH), repo.seenTipsFlow.first())
        repo.resetTips()
        assertEquals(emptySet(), repo.seenTipsFlow.first())
    }

    @Test fun aFullPhoneKeepsTheOldSettingInsteadOfClosingTheApp() = runAppTest {
        val full = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("write failed: ENOSPC (No space left on device)")
        }
        val repo = SettingsRepository(full)
        repo.setHaptics(false)
        repo.saveActiveSession("{}")
        assertTrue(repo.deviceId().isNotBlank())
    }
}

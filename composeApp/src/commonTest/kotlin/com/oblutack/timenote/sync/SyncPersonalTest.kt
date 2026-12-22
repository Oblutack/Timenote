package com.oblutack.timenote.sync

import com.oblutack.timenote.backup.BackupService
import com.oblutack.timenote.backup.ImportResult
import com.oblutack.timenote.backup.MemoryArchive
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.feature_history.domain.SavedSearch
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import com.oblutack.timenote.feature_timer.domain.SessionTemplate
import com.oblutack.timenote.testutil.FakeCheckpoint
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId
import com.oblutack.timenote.testutil.FakeRemoteStore
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.testutil.PersonalDevice
import com.oblutack.timenote.testutil.runAppTest
import com.oblutack.timenote.testutil.testNote
import com.oblutack.timenote.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Goals, templates, the Inbox, day pages and smart folders in the backup file and in sync. */
class SyncPersonalTest {
    private class Device(name: String, scope: TestScope, cloud: FakeRemoteStore, clock: Clock) {
        val dao = FakeTimenoteDao()
        val repo = SessionRepository(dao, scope.backgroundScope, FakeDefaultTagsState(seeded = true), FakeDeviceId(name), now = { clock.now })
        val personal = PersonalDevice(dao, name, repo.writeLock) { clock.now }
        val engine = SyncEngine(dao, cloud, FakeCheckpoint(), FakeDeviceId(name), repo.writeLock, now = { clock.now }, personal = personal.store)
        val backup = BackupService(dao, FakeDeviceId(name), { clock.now }, repo.writeLock, personal.store, personal.settings)

        suspend fun sync() = (engine.sync() as SyncResult.Done).stats
        suspend fun fill() {
            personal.goals.save(Goal("g1", GoalKind.ALL, null, GoalPeriod.DAILY, 60, 5))
            personal.templates.save(SessionTemplate("t1", "Writing", "Write", "f1", listOf("tag"), 25, "one\ntwo", 6))
            personal.inbox.add("Call the printer")
            personal.days.saveNote(20_000, "A good day")
            personal.days.savePlan(20_001, "Chapter 4", "f1")
            personal.searches.save(SavedSearch("s1", "Long ones", "longer:1h"))
        }
        suspend fun view() = listOf(
            personal.goals.goals.first(), personal.templates.templates.first(), personal.inbox.items.first(),
            personal.days.page(20_000).first(), personal.days.page(20_001).first(), personal.searches.searches.first()
        )
    }

    private fun TestScope.devices(): Triple<Device, Device, Clock> {
        val cloud = FakeRemoteStore(); val clock = Clock()
        return Triple(Device("a", this, cloud, clock), Device("b", this, cloud, clock), clock)
    }

    @Test fun everythingReachesTheOtherPhoneAndThenNothingIsSentAgain() = runAppTest {
        val (a, b, _) = devices()
        a.fill()
        assertEquals(6, a.personal.edits, "each change tells sync")
        a.sync(); b.sync()
        assertEquals(a.view(), b.view())
        assertEquals(SyncStats(), a.sync()); assertEquals(SyncStats(), b.sync())
    }

    @Test fun aRemovalTravelsAndAnOlderCopyDoesNotBringItBack() = runAppTest {
        val (a, b, clock) = devices()
        a.fill(); a.sync(); b.sync()
        clock.tick()
        b.personal.goals.delete("g1"); b.personal.inbox.delete(b.personal.inbox.items.first().single().id); b.personal.searches.delete("s1")
        b.sync(); a.sync()
        assertTrue(a.personal.goals.goals.first().isEmpty())
        assertTrue(a.personal.inbox.items.first().isEmpty())
        assertTrue(a.personal.searches.searches.first().isEmpty())
        assertEquals("Writing", a.personal.templates.templates.first().single().name)
        a.sync(); b.sync()
        assertEquals(a.view(), b.view())
    }

    @Test fun changesMadeOnBothPhonesAreBothKept() = runAppTest {
        val (a, b, clock) = devices()
        a.fill(); a.sync(); b.sync()
        clock.tick(); a.personal.days.saveNote(20_001, "Slept badly")
        clock.tick(); b.personal.days.savePlan(20_001, "Chapter 5", null)
        clock.tick(); a.personal.goals.save(Goal("g1", GoalKind.ALL, null, GoalPeriod.DAILY, 90, 5)); b.personal.inbox.add("Second note")
        a.sync(); b.sync(); a.sync()
        assertEquals(a.view(), b.view())
        val page = a.personal.days.page(20_001).first()
        assertEquals("Slept badly" to "Chapter 5", page.note to page.planTitle)
        assertEquals(90, b.personal.goals.goals.first().single().targetMinutes)
        assertEquals(2, a.personal.inbox.items.first().size)
    }

    @Test fun theMergeDoesNotDependOnTheOrder() = runAppTest {
        val (a, b, clock) = devices()
        a.fill(); clock.tick(); b.fill(); b.personal.goals.delete("g1")
        val x = a.personal.store.snapshot()!!; val y = b.personal.store.snapshot()!!
        assertEquals(mergePersonal(x, y), mergePersonal(y, x))
        assertEquals(mergePersonal(x, x), x)
        assertNull(mergePersonal(x, y).goals.getValue("g1").value, "the later removal wins")
    }

    @Test fun aPhoneWithoutExtrasUploadsNoFileForThem() = runAppTest {
        val cloud = FakeRemoteStore(); val a = Device("a", this, cloud, Clock())
        a.repo.saveTimenote(testNote("n"))
        a.sync()
        assertFalse(SyncPaths.PERSONAL_FILE in cloud.snapshot())
    }

    @Test fun wipingTheCloudStopsSyncOnTheOtherPhoneAndKeepsItsExtras() = runAppTest {
        val cloud = FakeRemoteStore(); val clock = Clock()
        val a = Device("a", this, cloud, clock); val b = Device("b", this, cloud, clock)
        a.fill(); a.repo.saveTimenote(testNote("n")); a.sync(); b.sync()
        val before = b.view()
        com.oblutack.timenote.drive.deleteEverythingInAppFolder(cloud)
        assertEquals(SyncResult.CloudRemoved, b.engine.sync())
        assertEquals(before, b.view())
        assertEquals(1, b.dao.getAllTimenotesOnce().size)
    }

    // --- the backup file ---

    @Test fun aBackupBringsEverythingBackOnANewPhoneIncludingTheSettings() = runAppTest {
        val (a, b, _) = devices()
        a.fill(); a.repo.saveTimenote(testNote("n"))
        a.personal.settings.setThemeMode(ThemeMode.Light)
        a.personal.settings.setStreakMinMinutes(30)
        a.personal.settings.toggleStreakRestDay(7)
        a.personal.settings.setAppLock(true)
        a.personal.settings.updateReminders { it.copy(streakOn = true, streakMinute = 1200) }
        val file = MemoryArchive()
        assertTrue(a.backup.export(file).extras)
        b.personal.settings.ensureThemeDefault(existingUser = false)

        val done = b.backup.import(file) as ImportResult.Done
        assertEquals(6, done.extrasChanged)
        assertTrue(done.settingsRestored)
        assertEquals(a.view(), b.view())
        val s = b.personal.settings
        assertEquals(ThemeMode.Light, s.themeModeFlow.first())
        assertEquals(30, s.streakRulesFlow.first().minMinutes)
        assertEquals(1, s.streakRulesFlow.first().restDays.size)
        assertEquals(1200, s.reminderSettingsFlow.first().streakMinute)
        assertFalse(s.reminderSettingsFlow.first().streakOn, "a reminder needs this phone's permission first")
        assertFalse(s.appLockFlow.first(), "the lock belongs to the phone")

        val again = b.backup.import(file) as ImportResult.Done
        assertEquals(0 to false, again.extrasChanged to again.settingsRestored)
    }

    @Test fun importingOnAPhoneInUseKeepsItsSettingsAndItsNewerExtras() = runAppTest {
        val (a, b, clock) = devices()
        a.fill(); a.personal.settings.setThemeMode(ThemeMode.Light)
        val file = MemoryArchive().also { a.backup.export(it) }
        clock.tick()
        b.repo.saveTimenote(testNote("mine")); b.personal.settings.setThemeMode(ThemeMode.Dark)
        b.personal.days.saveNote(20_000, "My own words")
        val done = b.backup.import(file) as ImportResult.Done
        assertFalse(done.settingsRestored)
        assertEquals(ThemeMode.Dark, b.personal.settings.themeModeFlow.first())
        assertEquals("My own words", b.personal.days.page(20_000).first().note)
        assertEquals("Chapter 4", b.personal.days.page(20_001).first().planTitle)
    }

    @Test fun aBackupFromBeforeTwoPointZeroStillImports() = runAppTest {
        val (a, b, _) = devices()
        a.repo.saveTimenote(testNote("n"))
        val old = MemoryArchive().also { BackupService(a.dao, FakeDeviceId("a")).export(it) }
        val done = b.backup.import(old) as ImportResult.Done
        assertEquals(1, done.notesAdded)
        assertEquals(0, done.skipped + done.extrasChanged)
        assertFalse(done.settingsRestored)
    }

    @Test fun settingsOfTheWrongKindAreLeftOut() = runAppTest {
        val s = PersonalDevice(FakeTimenoteDao(), "a", com.oblutack.timenote.data.repository.WriteLock()) { 1L }.settings
        val bad = SyncJson.parseToJsonElement("""{"streak_min_minutes":"many","theme_mode":7,"hidden_items":"x","enable_haptics":false,"unknown":1}""")
        s.importSettings(bad as kotlinx.serialization.json.JsonObject)
        assertFalse(s.enableHapticsFlow.first())
        assertNull(s.themeModeFlow.first())
        assertTrue(s.hiddenItemsFlow.first().isEmpty())
    }
}

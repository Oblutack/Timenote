package com.oblutack.timenote.feature_timer

import androidx.lifecycle.viewModelScope
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.feature_timer.domain.ActiveSessionBackup
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand
import com.oblutack.timenote.feature_timer.presentation.TimerAction
import com.oblutack.timenote.feature_timer.presentation.TimerViewModel
import com.oblutack.timenote.testutil.FakeAudioRecorder
import com.oblutack.timenote.testutil.FakeDataStore
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.testutil.FakeTimerServiceManager
import com.oblutack.timenote.testutil.runAppTest
import com.oblutack.timenote.testutil.testFolder
import com.oblutack.timenote.testutil.testTag
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.feature_timer.presentation.noteLabelColor
import com.oblutack.timenote.core.DirectoryAudioFiles
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId

private const val BASE = 1_000_000L

/** Everything a TimerViewModel needs, wired to fakes and to the test scheduler's virtual clock. */
private class Env(val scope: TestScope) {
    val clock: () -> Long = { BASE + scope.currentTime }
    val sessions = SessionRepository(FakeTimenoteDao(), scope.backgroundScope, FakeDefaultTagsState(), FakeDeviceId(), clock)
    val store = FakeDataStore()
    val settings = SettingsRepository(store)
    val service = FakeTimerServiceManager()
    val dnd = com.oblutack.timenote.testutil.FakeDoNotDisturb()
    val silencer = com.oblutack.timenote.core.SessionSilencer(dnd, settings)
    val recorder = FakeAudioRecorder()
    val audioFiles = DirectoryAudioFiles("/fake")
    val commands = MutableSharedFlow<TimerServiceCommand>(extraBufferCapacity = 1)

    private var created: TimerViewModel? = null
    val vm: TimerViewModel
        get() = created ?: TimerViewModel(sessions, settings, service, recorder, audioFiles, commands, clock, silencer).also { created = it }

    val state get() = vm.state.value

    fun advance(millis: Long) {
        scope.advanceTimeBy(millis)
        scope.runCurrent()
    }

    fun close() { created?.viewModelScope?.cancel() }
}

/** A store whose first read takes a while, like the phone's storage when the app is started cold. */
private class SlowStartDataStore(private val inner: DataStore<Preferences>, private val delayMillis: Long) : DataStore<Preferences> {
    override val data: Flow<Preferences> = flow { delay(delayMillis); emitAll(inner.data) }
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = inner.updateData(transform)
}

private suspend fun TestScope.timerTest(block: suspend Env.() -> Unit) {
    val env = Env(this)
    try {
        env.block()
    } finally {
        env.close()
    }
}

class TimerViewModelTest {

    @Test fun startBeginsSessionAndStartsService() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)

            assertTrue(state.isRunning)
            assertFalse(state.isPaused)
            assertEquals(1, service.startCalls)
            assertEquals(listOf("Session Started"), state.timelineEvents.map { it.title })
            assertNotNull(settings.activeSessionBackupFlow.first(), "a backup is written so the session survives process death")
        }
    }

    @Test fun startingTwiceIsIgnored() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.Start)
            assertEquals(1, service.startCalls)
            assertEquals(1, state.timelineEvents.size)
        }
    }

    @Test fun displayClockFollowsElapsedTime() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(65_000)
            assertEquals("00:01:05", state.displayTime)
        }
    }

    @Test fun pauseAndResumeAreTimestampedOnTheTimeline() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            assertTrue(state.isPaused)
            advance(30_000)
            vm.onAction(TimerAction.Resume)
            assertFalse(state.isPaused)

            val events = state.timelineEvents // newest first
            assertEquals("Resumed (Break was 00:00:30)", events[0].title)
            assertEquals("00:01:30", events[0].timestamp)
            assertEquals(EventType.PAUSE, events[1].type)
            assertEquals("00:01:00", events[1].timestamp)
        }
    }

    @Test fun displayClockFreezesWhilePausedAndPauseClockRuns() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            advance(20_000)
            assertEquals("00:01:00", state.displayTime)
            assertEquals("00:00:20", state.currentPauseTime)
        }
    }

    @Test fun theRingGetsTheClockAndTheBreakAsNumbers() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(90_000)
            assertEquals(90L, state.elapsedSeconds)
            assertEquals(0L, state.pauseSeconds)
            vm.onAction(TimerAction.Pause)
            advance(20_000)
            assertEquals(90L, state.elapsedSeconds, "the session clock is frozen while paused")
            assertEquals(20L, state.pauseSeconds)
            vm.onAction(TimerAction.Resume)
            advance(10_000)
            assertEquals(120L, state.elapsedSeconds, "90 s of work, 20 s of break and 10 s more: the clock counts all of it")
            assertEquals(0L, state.pauseSeconds)
        }
    }

    @Test fun endingSavesTimenoteWithActiveAndPauseTime() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateSessionTitle("Deep work"))
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            advance(30_000)
            vm.onAction(TimerAction.Resume)
            advance(30_000)
            vm.onAction(TimerAction.End)

            assertNotNull(state.summary, "the summary is shown every time a session ends")
            vm.onAction(TimerAction.SaveSession)

            val saved = sessions.timenotes.value.single()
            assertEquals("Deep work", saved.title)
            assertEquals(90, saved.activeSeconds)
            assertEquals(30, saved.pauseSeconds)
            assertEquals("00:02:00", saved.duration)
            assertEquals(1, service.stopCalls)
            assertFalse(state.isRunning)
            assertNull(settings.activeSessionBackupFlow.first(), "the backup is cleared once saved")
        }
    }

    @Test fun untitledSessionGetsADefaultTitle() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            assertEquals("Untitled session", sessions.timenotes.value.single().title)
        }
    }

    @Test fun endingWhilePausedCountsTheOpenPause() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            advance(40_000)
            vm.onAction(TimerAction.EndFromNotification)

            val saved = sessions.timenotes.value.single()
            assertEquals(60, saved.activeSeconds)
            assertEquals(40, saved.pauseSeconds)
        }
    }

    @Test fun endingFromTheNotificationOffersUndo() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateSessionTitle("Deep work"))
            advance(60_000)
            vm.onAction(TimerAction.EndFromNotification)

            assertEquals(1, sessions.timenotes.value.size)
            assertEquals(listOf("Deep work" to "00:01:00"), service.endUndoOffers)
        }
    }

    @Test fun undoBringsTheSessionBackAndCountsTheGapAsABreak() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateSessionTitle("Deep work"))
            vm.onAction(TimerAction.AddNoteText("an idea"))
            advance(60_000)
            vm.onAction(TimerAction.EndFromNotification)
            advance(3_000)
            vm.onAction(TimerAction.UndoEnd)
            advance(1)

            assertTrue(state.isRunning)
            assertFalse(state.isPaused)
            assertEquals("Deep work", state.sessionTitle)
            assertEquals(0, sessions.timenotes.value.size, "the saved copy is gone, not in the trash")
            assertTrue(state.timelineEvents.any { it.title.contains("an idea") })
            assertTrue(state.timelineEvents.any { it.title.startsWith("Resumed (Break was 00:00:03") })
            assertEquals(1, service.cancelEndUndoCalls)

            advance(30_000)
            vm.onAction(TimerAction.EndFromNotification)
            val saved = sessions.timenotes.value.single()
            assertEquals(90, saved.activeSeconds)
            assertEquals(3, saved.pauseSeconds)
            assertEquals("Deep work", saved.title)
        }
    }

    @Test fun undoWorksFromTheNotificationButtonCommand() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            commands.tryEmit(TimerServiceCommand.END)
            advance(1_000)
            commands.tryEmit(TimerServiceCommand.UNDO_END)
            advance(1)

            assertTrue(state.isRunning)
            assertEquals(0, sessions.timenotes.value.size)
        }
    }

    @Test fun undoOfAPausedSessionKeepsItPaused() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            advance(20_000)
            vm.onAction(TimerAction.EndFromNotification)
            advance(2_000)
            vm.onAction(TimerAction.UndoEnd)
            advance(1)

            assertTrue(state.isRunning)
            assertTrue(state.isPaused)
            advance(8_000)
            vm.onAction(TimerAction.Resume)
            advance(10_000)
            vm.onAction(TimerAction.EndFromNotification)
            val saved = sessions.timenotes.value.single()
            assertEquals(70, saved.activeSeconds)
            assertEquals(30, saved.pauseSeconds)
        }
    }

    @Test fun undoTooLateDoesNothing() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.EndFromNotification)
            advance(9_000)
            vm.onAction(TimerAction.UndoEnd)
            advance(1)

            assertFalse(state.isRunning)
            assertEquals(1, sessions.timenotes.value.size)
        }
    }

    @Test fun undoAfterANewSessionStartedDoesNothing() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.EndFromNotification)
            advance(2_000)
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UndoEnd)
            advance(1)

            assertTrue(state.isRunning)
            assertEquals(1, sessions.timenotes.value.size, "the first session stays saved")
            assertEquals(1, state.timelineEvents.size, "the new session was not mixed with the old one")
        }
    }

    @Test fun undoIsOnlyOfferedForEndFromTheNotification() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            advance(1_000)
            vm.onAction(TimerAction.UndoEnd)
            advance(1)

            assertTrue(service.endUndoOffers.isEmpty())
            assertFalse(state.isRunning)
            assertEquals(1, sessions.timenotes.value.size)
        }
    }

    @Test fun endingWithTagsSelectedStillShowsTheSummaryAndSavesThemOnSave() = runAppTest {
        timerTest {
            sessions.saveTag(testTag("focus", "Focus"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.ToggleCategory(sessions.tags.value.first { it.id == "focus" }))
            advance(10_000)
            vm.onAction(TimerAction.End)

            assertNotNull(state.summary)
            assertTrue(sessions.timenotes.value.isEmpty(), "nothing is saved until the summary is left")
            vm.onAction(TimerAction.SaveSession)
            assertNull(state.summary)
            assertEquals(listOf("Focus"), sessions.timenotes.value.single().tags.map { it.name })
        }
    }

    @Test fun selectedFolderIsSavedWithTheTimenote() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("writing"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.SelectFolder(sessions.folders.value.single()))
            advance(10_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            assertEquals("writing", sessions.timenotes.value.single().folderId)
        }
    }

    // --- the chips are filled in from the last session ---

    private fun com.oblutack.timenote.data.repository.SessionRepository.saveLastSession(folderId: String?, tagIds: List<String>) {
        saveTimenote(
            com.oblutack.timenote.testutil.testNote("last", createdAt = 5_000L)
                .copy(folderId = folderId, tags = tagIds.map { id -> testTag(id, id) })
        )
    }

    @Test fun aNewSessionStartsWithTheFolderAndTagsOfTheLastOne() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("writing"))
            sessions.saveTag(testTag("focus", "Focus"))
            sessions.saveLastSession("writing", listOf("focus"))
            vm
            advance(0)

            assertEquals("writing", state.selectedFolder?.id)
            assertEquals(listOf("focus"), state.selectedCategories.map { it.id })
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            assertEquals("writing", sessions.timenotes.value.first { it.id != "last" }.folderId, "and they are saved with the new session")
        }
    }

    @Test fun withoutAnyEarlierSessionNothingIsChosen() = runAppTest {
        timerTest {
            vm
            advance(0)
            assertNull(state.selectedFolder)
            assertTrue(state.selectedCategories.isEmpty())
        }
    }

    @Test fun aFolderTheSessionIsStartedFromIsNotReplaced() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("writing"))
            sessions.saveFolder(testFolder("reading"))
            sessions.saveLastSession("writing", emptyList())
            vm.onAction(TimerAction.PrepareInFolder("reading", null))
            advance(0)
            assertEquals("reading", state.selectedFolder?.id)
        }
    }

    @Test fun clearingTheChipsIsNotUndoneWhenMoreSessionsArrive() = runAppTest {
        timerTest {
            sessions.saveTag(testTag("focus", "Focus"))
            sessions.saveLastSession(null, listOf("focus"))
            vm
            advance(0)
            assertEquals(1, state.selectedCategories.size)

            vm.onAction(TimerAction.ToggleCategory(state.selectedCategories.single()))
            sessions.saveTimenote(com.oblutack.timenote.testutil.testNote("other", createdAt = 9_000L))
            advance(0)
            assertTrue(state.selectedCategories.isEmpty(), "the person cleared it; the list changing must not bring it back")
        }
    }

    @Test fun aDeletedTagOrFolderOfTheLastSessionIsSimplyLeftOut() = runAppTest {
        timerTest {
            sessions.saveLastSession("gone-folder", listOf("gone-tag"))
            vm
            advance(0)
            assertNull(state.selectedFolder)
            assertTrue(state.selectedCategories.isEmpty())
        }
    }

    @Test fun changingTheChipsWhileRunningUpdatesTheRunningSession() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("writing"))
            sessions.saveTag(testTag("focus", "Focus"))
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.SelectFolder(sessions.folders.value.first { it.id == "writing" }))
            vm.onAction(TimerAction.ToggleCategory(sessions.tags.value.first { it.id == "focus" }))
            advance(0)
            val backup = Json { ignoreUnknownKeys = true }.decodeFromString<ActiveSessionBackup>(settings.activeSessionBackupFlow.first()!!)
            assertEquals("writing", backup.selectedFolderId)
            assertEquals(listOf("focus"), backup.selectedCategoryIds)
        }
    }

    // --- the summary at the end of a session (F9, F10) ---

    @Test fun theSummaryShowsFocusBreaksAndNotes() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            advance(20_000)
            vm.onAction(TimerAction.Resume)
            advance(40_000)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("an idea"))
            vm.onAction(TimerAction.SaveNote)
            vm.onAction(TimerAction.End)

            val summary = state.summary!!
            assertEquals(100, summary.activeSeconds)
            assertEquals(20, summary.pauseSeconds)
            assertEquals(120, summary.totalSeconds)
            assertEquals(1, summary.noteCount)
        }
    }

    @Test fun closingTheSummaryNeverLosesTheSession() = runAppTest {
        timerTest {
            sessions.saveTag(testTag("focus", "Focus"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.ToggleCategory(sessions.tags.value.first { it.id == "focus" }))
            advance(10_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession) // what swiping the sheet away does
            val saved = sessions.timenotes.value.single()
            assertEquals(listOf("Focus"), saved.tags.map { it.name }, "the tags chosen are kept, not dropped")
            assertEquals(10, saved.activeSeconds)
        }
    }

    @Test fun theBackupStaysUntilTheSessionIsSavedSoAKillDuringTheSummaryLosesNothing() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.End)
            assertNotNull(settings.activeSessionBackupFlow.first(), "still there while the summary is open")
            vm.onAction(TimerAction.SaveSession)
            assertNull(settings.activeSessionBackupFlow.first())
        }
    }

    @Test fun aTitleChangedInTheSummaryIsSavedAndShownInTheEndEvent() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.UpdateSessionTitle("Renamed"))
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.single()
            assertEquals("Renamed", saved.title)
            assertEquals("Session Ended: Renamed", saved.timelineEvents.first { it.type == EventType.END }.title)
        }
    }

    @Test fun keepGoingTakesTheEndBackAndCountsTheGapAsABreak() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.End)
            advance(15_000) // the summary was open for 15 s
            vm.onAction(TimerAction.KeepGoing)

            assertNull(state.summary)
            assertTrue(state.isRunning)
            assertFalse(state.isPaused)
            assertTrue(state.timelineEvents.none { it.type == EventType.END }, "the end is gone from the timeline")
            assertEquals("Resumed (Break was 00:00:15)", state.timelineEvents.first().title)
            assertEquals(2, service.startCalls, "the service is started again")

            advance(30_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.single()
            assertEquals(90, saved.activeSeconds, "60 s before and 30 s after")
            assertEquals(15, saved.pauseSeconds, "the gap is a break, not work")
        }
    }

    @Test fun keepGoingAfterEndingWhilePausedStaysPaused() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.Pause)
            advance(10_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.KeepGoing)
            assertTrue(state.isRunning)
            assertTrue(state.isPaused)
            assertNotNull(settings.activeSessionBackupFlow.first())
        }
    }

    @Test fun discardingThrowsTheSessionAwayAndKeepsTheChips() = runAppTest {
        timerTest {
            sessions.saveTag(testTag("focus", "Focus"))
            vm.onAction(TimerAction.UpdateSessionTitle("Oops"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.ToggleCategory(sessions.tags.value.first { it.id == "focus" }))
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.DiscardSession)

            assertTrue(sessions.timenotes.value.isEmpty(), "nothing is saved")
            assertNull(state.summary)
            assertFalse(state.isRunning)
            assertEquals("", state.sessionTitle)
            assertEquals(listOf("focus"), state.selectedCategories.map { it.id }, "the chips stay for the next session")
            assertNull(settings.activeSessionBackupFlow.first(), "and a restart does not bring it back")
        }
    }

    @Test fun savingOrDiscardingWithoutASummaryDoesNothing() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.SaveSession)
            vm.onAction(TimerAction.DiscardSession)
            vm.onAction(TimerAction.KeepGoing)
            assertTrue(state.isRunning)
            assertTrue(sessions.timenotes.value.isEmpty())
        }
    }

    // --- editing the running session's timeline (F8) ---

    private fun com.oblutack.timenote.feature_timer.presentation.TimerViewModel.addNote(text: String, color: androidx.compose.ui.graphics.Color? = null) {
        onAction(TimerAction.OpenAddNoteDialog)
        onAction(TimerAction.UpdateDialogNoteText(text))
        if (color != null) onAction(TimerAction.UpdateDialogNoteColor(color))
        onAction(TimerAction.SaveNote)
    }

    @Test fun aNoteCanBeEditedWhileRunning() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.addNote("teh idea")
            val note = state.timelineEvents.first { it.type == EventType.NOTE }

            vm.onAction(TimerAction.EditNote(note.id))
            assertTrue(state.isAddNoteDialogOpen)
            assertEquals(note.id, state.editingNoteId)
            assertEquals("teh idea", state.dialogNoteText, "the sheet opens on the note's own text, without the prefix")

            vm.onAction(TimerAction.UpdateDialogNoteText("the idea"))
            vm.onAction(TimerAction.UpdateDialogNoteColor(androidx.compose.ui.graphics.Color(0xFFE53935)))
            vm.onAction(TimerAction.SaveNote)

            val edited = state.timelineEvents.first { it.id == note.id }
            assertEquals("Note: the idea", edited.title)
            assertEquals(androidx.compose.ui.graphics.Color(0xFFE53935), edited.color)
            assertEquals(note.timestamp, edited.timestamp, "the time of the note does not change")
            assertEquals(state.timelineEvents.size, state.timelineEvents.map { it.id }.distinct().size)
            assertFalse(state.isAddNoteDialogOpen)
            assertNull(state.editingNoteId)

            val backup = Json { ignoreUnknownKeys = true }.decodeFromString<ActiveSessionBackup>(settings.activeSessionBackupFlow.first()!!)
            assertTrue(backup.timelineEvents.any { it.title == "Note: the idea" }, "the edit is in the backup too")
        }
    }

    @Test fun cancellingAnEditChangesNothingAndBringsBackTheDraft() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.addNote("original")
            val note = state.timelineEvents.first { it.type == EventType.NOTE }

            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("half-typed new note"))
            vm.onAction(TimerAction.DismissAddNoteDialog)

            vm.onAction(TimerAction.EditNote(note.id))
            vm.onAction(TimerAction.UpdateDialogNoteText("changed my mind"))
            vm.onAction(TimerAction.CloseAddNoteDialog)

            assertEquals("Note: original", state.timelineEvents.first { it.id == note.id }.title)
            assertNull(state.editingNoteId)
            assertEquals("half-typed new note", state.dialogNoteText, "the note that was being typed is back")
        }
    }

    @Test fun anEditWithNoTextIsIgnored() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.addNote("keep me")
            val note = state.timelineEvents.first { it.type == EventType.NOTE }
            vm.onAction(TimerAction.EditNote(note.id))
            vm.onAction(TimerAction.UpdateDialogNoteText("   "))
            vm.onAction(TimerAction.SaveNote)
            assertEquals("Note: keep me", state.timelineEvents.first { it.id == note.id }.title)
        }
    }

    @Test fun theEntriesFromTheClockCannotBeEditedOrDeleted() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.Pause)
            val before = state.timelineEvents
            before.forEach { vm.onAction(TimerAction.EditNote(it.id)); vm.onAction(TimerAction.DeleteWaypoint(it.id)) }
            assertEquals(before, state.timelineEvents)
            assertFalse(state.isAddNoteDialogOpen)
        }
    }

    @Test fun deletingAWaypointRemovesItAndOffersUndo() = runAppTest {
        timerTest {
            val offered = mutableListOf<com.oblutack.timenote.feature_timer.domain.DeletedWaypoint>()
            vm.waypointDeleted.onEach { offered += it }.launchIn(backgroundScope)
            advance(0)

            vm.onAction(TimerAction.Start)
            vm.addNote("one")
            val note = state.timelineEvents.first { it.type == EventType.NOTE }
            vm.onAction(TimerAction.DeleteWaypoint(note.id))
            advance(0)

            assertTrue(state.timelineEvents.none { it.id == note.id })
            assertEquals(listOf(note.id), offered.map { it.event.id })
            assertTrue(state.timelineEvents.last().isLastItem, "the last entry still closes the line")
        }
    }

    @Test fun undoPutsTheWaypointBackWhereItWasEvenAfterNewerEntries() = runAppTest {
        timerTest {
            val offered = mutableListOf<com.oblutack.timenote.feature_timer.domain.DeletedWaypoint>()
            vm.waypointDeleted.onEach { offered += it }.launchIn(backgroundScope)
            advance(0)

            vm.onAction(TimerAction.Start)
            vm.addNote("first")
            vm.addNote("second")
            vm.addNote("third")
            val titlesBefore = state.timelineEvents.map { it.title }
            val second = state.timelineEvents.first { it.title == "Note: second" }

            vm.onAction(TimerAction.DeleteWaypoint(second.id))
            advance(0)
            vm.addNote("fourth") // a newer entry arrives while the Undo offer is up
            vm.onAction(TimerAction.RestoreWaypoint(offered.single()))

            assertEquals(
                listOf("Note: fourth") + titlesBefore,
                state.timelineEvents.map { it.title },
                "the entry is back between first and third, and the newer one stays on top"
            )
            vm.onAction(TimerAction.RestoreWaypoint(offered.single()))
            assertEquals(1, state.timelineEvents.count { it.id == second.id }, "restoring twice does not duplicate it")
        }
    }

    @Test fun editingAndDeletingWorkOnlyWhileTheSessionRuns() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.addNote("x")
            val note = state.timelineEvents.first { it.type == EventType.NOTE }
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            vm.onAction(TimerAction.EditNote(note.id))
            vm.onAction(TimerAction.DeleteWaypoint(note.id))
            assertFalse(state.isAddNoteDialogOpen)
            assertTrue(state.timelineEvents.any { it.id == note.id })
        }
    }

    // --- the Interrupted button (F31) ---

    @Test fun interruptedAddsAFixedNoteAtThisMomentAndTheClockKeepsRunning() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(90_000)
            vm.onAction(TimerAction.LogInterruption)

            val entry = state.timelineEvents.first()
            assertEquals("Note: Interrupted", entry.title)
            assertEquals(EventType.NOTE, entry.type)
            assertEquals(com.oblutack.timenote.ui.theme.Palette.Coral, entry.color)
            assertEquals("00:01:30", entry.timestamp)
            assertTrue(state.isRunning)
            assertFalse(state.isPaused, "an interruption does not pause the session")

            advance(30_000)
            vm.onAction(TimerAction.End)
            assertEquals(120, state.summary!!.activeSeconds, "all of it counts as work time")
            assertEquals(1, state.summary!!.noteCount)
        }
    }

    @Test fun interruptedDoesNothingWhenNoSessionRuns() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.LogInterruption)
            assertTrue(state.timelineEvents.isEmpty())
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.End)
            val before = state.timelineEvents
            vm.onAction(TimerAction.LogInterruption)
            assertEquals(before, state.timelineEvents, "not once the session has ended either")
        }
    }

    @Test fun severalInterruptionsAreAllKept() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.LogInterruption)
            advance(10_000)
            vm.onAction(TimerAction.LogInterruption)
            assertEquals(2, state.timelineEvents.count { it.title == "Note: Interrupted" })
        }
    }

    @Test fun theUndoOfAnInterruptionRemovesItWithoutAnotherUndoOffer() = runAppTest {
        timerTest {
            val logged = mutableListOf<String>()
            val deleted = mutableListOf<com.oblutack.timenote.feature_timer.domain.DeletedWaypoint>()
            vm.interruptionLogged.onEach { logged += it }.launchIn(backgroundScope)
            vm.waypointDeleted.onEach { deleted += it }.launchIn(backgroundScope)
            advance(0)

            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.LogInterruption)
            advance(0)
            assertEquals(listOf(state.timelineEvents.first().id), logged)

            vm.onAction(TimerAction.UndoInterruption(logged.single()))
            advance(0)
            assertTrue(state.timelineEvents.none { it.title == "Note: Interrupted" })
            assertTrue(deleted.isEmpty(), "taking the tap back is not a deletion that needs its own Undo")
        }
    }

    @Test fun anInterruptionCanBeEditedToSayWhatItWas() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.LogInterruption)
            val entry = state.timelineEvents.first()
            vm.onAction(TimerAction.EditNote(entry.id))
            assertEquals("Interrupted", state.dialogNoteText)
            vm.onAction(TimerAction.UpdateDialogNoteText("Interrupted: phone call"))
            vm.onAction(TimerAction.SaveNote)
            assertEquals("Note: Interrupted: phone call", state.timelineEvents.first { it.id == entry.id }.title)
        }
    }

    @Test fun anInterruptionIsSavedWithTheSession() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.LogInterruption)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            assertTrue(sessions.timenotes.value.single().timelineEvents.any { it.title == "Note: Interrupted" })
        }
    }

    // --- the forgotten timer (F33) ---

    private val threeHours = 3 * 60 * 60 * 1000L

    @Test fun startingASessionSchedulesTheQuestionForThreeHoursWithoutHistory() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            assertEquals(listOf(threeHours), service.scheduledChecks)
        }
    }

    @Test fun peopleWhoWorkLongBlocksAreAskedLater() = runAppTest {
        timerTest {
            repeat(5) { i -> sessions.saveTimenote(com.oblutack.timenote.testutil.testNote("long$i", createdAt = 1_000L + i, activeSeconds = 5 * 3600)) }
            vm.onAction(TimerAction.Start)
            assertEquals(listOf(10 * 60 * 60 * 1000L), service.scheduledChecks, "twice the typical five hours")
        }
    }

    @Test fun endingTheSessionCancelsTheQuestion() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            assertEquals(0, service.cancelCheckCalls)
            advance(5_000)
            vm.onAction(TimerAction.End)
            assertEquals(1, service.cancelCheckCalls)
        }
    }

    @Test fun aRestoredSessionIsAskedAboutAfterTheRestOfTheTime() = runAppTest {
        timerTest {
            // the session was started 10 s ago in the fake clock's terms; the backup helper uses a start 30 s earlier
            settings.saveActiveSession(backup())
            assertTrue(state.isRunning)
            assertEquals(1, service.scheduledChecks.size)
            assertTrue(service.scheduledChecks.single() < threeHours, "the time that already passed is taken off")
            assertTrue(service.scheduledChecks.single() > threeHours - 10 * 60 * 1000L)
        }
    }

    @Test fun askingOnlyWorksWhileASessionRuns() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.AskStillWorking)
            assertNull(state.stillWorking)
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.AskStillWorking)
            assertNull(state.stillWorking, "not while the summary of an ended session is open")
        }
    }

    @Test fun thePromptSaysHowLongItRanAndHowLongAgoAnythingWasDone() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.addNote("last thing I wrote")
            advance(3 * 60 * 60 * 1000L)

            vm.onAction(TimerAction.AskStillWorking)
            val prompt = state.stillWorking!!
            assertEquals(60 + 3 * 3600, prompt.totalSeconds)
            assertEquals(3 * 3600, prompt.sinceLastActivitySeconds)
            assertTrue(prompt.canTrim)
        }
    }

    @Test fun keepGoingClosesThePromptAndAsksAgainInTwoHours() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.AskStillWorking)
            vm.onAction(TimerAction.StillWorkingKeepGoing)
            assertNull(state.stillWorking)
            assertTrue(state.isRunning)
            assertEquals(2 * 60 * 60 * 1000L, service.scheduledChecks.last())
        }
    }

    @Test fun endNowOpensTheSummaryWithAllTheTime() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(4 * 60 * 60 * 1000L)
            vm.onAction(TimerAction.AskStillWorking)
            vm.onAction(TimerAction.StillWorkingEndNow)
            assertNull(state.stillWorking)
            assertEquals(4 * 3600, state.summary!!.totalSeconds)
        }
    }

    @Test fun endAtLastActivityDropsTheForgottenTime() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.addNote("the last thing")
            advance(3 * 60 * 60 * 1000L + 30 * 60 * 1000L) // then it was forgotten for three and a half hours
            vm.onAction(TimerAction.AskStillWorking)
            vm.onAction(TimerAction.StillWorkingEndAtLastActivity)

            val summary = state.summary!!
            assertEquals(60, summary.activeSeconds, "only the minute before the last note counts")
            assertEquals(0, summary.pauseSeconds)
            assertEquals("00:01:00", state.timelineEvents.first { it.type == EventType.END }.timestamp, "the end is placed where the last activity was")

            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.single()
            assertEquals(60, saved.activeSeconds)
            assertEquals("00:01:00", saved.duration)
            assertEquals(1, service.cancelCheckCalls)
        }
    }

    @Test fun trimmingAfterAPauseKeepsThePauseAndDropsTheRest() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(120_000)
            vm.onAction(TimerAction.Pause) // last activity: at 2 minutes
            advance(5 * 60 * 60 * 1000L)   // forgotten while paused
            vm.onAction(TimerAction.AskStillWorking)
            vm.onAction(TimerAction.StillWorkingEndAtLastActivity)
            val summary = state.summary!!
            assertEquals(120, summary.activeSeconds)
            assertEquals(0, summary.pauseSeconds, "the break had only just begun")
        }
    }

    @Test fun keepGoingFromTheSummaryAfterATrimCountsTheForgottenTimeAsABreak() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.LogInterruption)
            advance(2 * 60 * 60 * 1000L)
            vm.onAction(TimerAction.AskStillWorking)
            vm.onAction(TimerAction.StillWorkingEndAtLastActivity)
            vm.onAction(TimerAction.KeepGoing)
            vm.onAction(TimerAction.End)
            assertEquals(60, state.summary!!.activeSeconds)
            assertEquals(2 * 3600, state.summary!!.pauseSeconds, "the two hours are a break, nothing is lost")
        }
    }

    @Test fun trimmingIsNotOfferedWhenTheLastActivityWasJustNow() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(30_000)
            vm.onAction(TimerAction.AskStillWorking)
            assertFalse(state.stillWorking!!.canTrim)
        }
    }

    @Test fun endingAnIdleTimerDoesNothing() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.End)
            assertNull(state.summary)
            assertTrue(sessions.timenotes.value.isEmpty())
        }
    }

    @Test fun notificationButtonsDrivePauseResumeAndEnd() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)

            commands.tryEmit(TimerServiceCommand.PAUSE)
            assertTrue(state.isPaused)
            commands.tryEmit(TimerServiceCommand.RESUME)
            assertFalse(state.isPaused)

            commands.tryEmit(TimerServiceCommand.END)
            assertFalse(state.isRunning)
            assertEquals(1, sessions.timenotes.value.size, "ending from the notification saves immediately")
        }
    }

    @Test fun theNotificationIsNotPostedAgainForTheTickingClock() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            // the phone ticks the clock by itself: only the start (and nothing else changing) posts
            assertTrue(service.notifications.size <= 2, "was ${service.notifications.size}")
            assertFalse(service.notifications.last().isPaused)
        }
    }

    @Test fun theNotificationCarriesTitleFolderAndNotes() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("writing", name = "Thesis"))
            vm.onAction(TimerAction.UpdateSessionTitle("Chapter 3"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.SelectFolder(sessions.folders.value.single()))
            advance(2_000)
            assertEquals("Chapter 3", service.notifications.last().title)
            assertEquals("Thesis", service.notifications.last().details)
            assertEquals(0xFF4CAF50.toInt(), service.notifications.last().accentArgb)
        }
    }

    @Test fun aNoteTypedInTheNotificationIsAddedAndShownThere() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            commands.tryEmit(TimerServiceCommand.AddNote("  call Sam back  "))
            advance(1_000)
            assertEquals(listOf("Note: call Sam back"), state.timelineEvents.filter { it.type == EventType.NOTE }.map { it.title })
            assertEquals("1 note", service.notifications.last().details)
            assertNotNull(settings.activeSessionBackupFlow.first(), "the note is in the crash backup too")
        }
    }

    @Test fun anEmptyOrLateNoteFromTheNotificationIsIgnored() = runAppTest {
        timerTest {
            commands.tryEmit(TimerServiceCommand.AddNote("nothing running"))
            assertTrue(state.timelineEvents.none { it.type == EventType.NOTE })
            vm.onAction(TimerAction.Start)
            advance(1_000)
            commands.tryEmit(TimerServiceCommand.AddNote("   "))
            assertTrue(state.timelineEvents.none { it.type == EventType.NOTE })
        }
    }

    @Test fun aBreakKeepsTheTitleAndCountsTheBreakFromItsStart() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateSessionTitle("Chapter 3"))
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.Pause)
            advance(4_000)
            val paused = service.notifications.last()
            assertTrue(paused.isPaused)
            assertEquals("Chapter 3", paused.title)
            assertTrue(paused.details.startsWith("On break"))
            assertEquals(BASE + 10_000, paused.clockBaseMillis, "the break clock counts from when the break began")
            vm.onAction(TimerAction.Resume)
            advance(1_000)
            assertFalse(service.notifications.last().isPaused)
        }
    }

    @Test fun theSessionStripIsOnlyBuiltWhereLiveUpdatesExist() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(130_000)
            assertNull(service.notifications.last().strip)
        }
        timerTest {
            service.supportsLiveUpdate = true
            vm.onAction(TimerAction.Start)
            advance(130_000)
            assertEquals(120, service.notifications.last().strip?.totalSeconds)
            val before = service.notifications.size
            advance(20_000)
            assertEquals(before, service.notifications.size, "the strip changes once a minute, not every second")
        }
    }

    @Test fun theFocusBlockShowsInTheNotificationAndFlipsToDone() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(1))
            vm.onAction(TimerAction.Start)
            advance(31_000)
            assertEquals(true, service.notifications.last().blockPercent in 49..52, "about half of the minute")
            advance(31_000)
            assertNull(service.notifications.last().blockPercent)
            assertTrue(service.notifications.last().details.contains("Block done"))
        }
    }

    @Test fun theLockScreenStaysPrivateUnlessTheSettingIsOn() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(1_000)
            assertFalse(service.notifications.last().showOnLockScreen)
            settings.setShowSessionOnLockScreen(true)
            advance(1_000)
            assertTrue(service.notifications.last().showOnLockScreen)
        }
    }

    @Test fun notesAreAddedToTheTimeline() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(20_000)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("Found the bug"))
            vm.onAction(TimerAction.SaveNote)

            assertFalse(state.isAddNoteDialogOpen)
            assertEquals("Note: Found the bug", state.timelineEvents.first().title)
            assertEquals("00:00:20", state.timelineEvents.first().timestamp)
        }
    }

    @Test fun blankNotesAreRejected() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("   "))
            vm.onAction(TimerAction.SaveNote)
            assertEquals(1, state.timelineEvents.size)
        }
    }

    @Test fun voiceMemoIsAttachedToTheTimeline() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.StartVoiceMemo)
            assertTrue(state.isRecordingVoiceMemo)
            assertTrue(recorder.lastFileName!!.startsWith("VoiceMemo_"))

            vm.onAction(TimerAction.StopVoiceMemo)
            assertFalse(state.isRecordingVoiceMemo)
            assertEquals("${recorder.lastFileName}.m4a", state.timelineEvents.first().audioPath, "a file name is stored, not a path")
        }
    }

    @Test fun voiceMemoWithoutMicrophoneDoesNotStartAndWarns() = runAppTest {
        timerTest {
            recorder.canRecord = false
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.StartVoiceMemo)

            assertFalse(state.isRecordingVoiceMemo, "must not show a recording that is not happening")
            assertTrue(state.voiceMemoUnavailable)

            // once recording works again the warning goes away
            recorder.canRecord = true
            vm.onAction(TimerAction.StartVoiceMemo)
            assertTrue(state.isRecordingVoiceMemo)
            assertFalse(state.voiceMemoUnavailable)
        }
    }

    @Test fun branchedSessionRemembersItsParent() = runAppTest {
        timerTest {
            sessions.saveTimenote(
                com.oblutack.timenote.testutil.testNote("parent", title = "Parent session")
            )
            vm.onAction(TimerAction.SetParentLinks("parent", "wp1"))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)

            val child = sessions.timenotes.value.first { it.id != "parent" }
            assertEquals("parent", child.parentTimenoteId)
            assertEquals("wp1", child.parentWaypointId)
        }
    }

    @Test fun branchBannerAndEventDoNotLeakIntoTheNextSession() = runAppTest {
        timerTest {
            sessions.saveTimenote(
                com.oblutack.timenote.testutil.testNote("parent", title = "Parent session")
                    .copy(timelineEvents = listOf(
                        com.oblutack.timenote.feature_timer.domain.TimelineEvent("wp1", "Waypoint", "00:00:05", EventType.NOTE)
                    ))
            )
            vm.onAction(TimerAction.SetParentLinks("parent", "wp1"))
            assertEquals("Parent session", state.parentSessionTitle)

            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)

            // the branch is finished: no banner, and a fresh session must not claim to be a branch
            assertNull(state.parentSessionTitle)
            assertNull(state.parentWaypointTitle)

            vm.onAction(TimerAction.Start)
            assertEquals(listOf("Session Started"), state.timelineEvents.map { it.title })
        }
    }

    @Test fun reEnteringTheTimerScreenDoesNotReapplyAnOldBranch() = runAppTest {
        timerTest {
            sessions.saveTimenote(com.oblutack.timenote.testutil.testNote("parent", title = "Parent session"))

            // user taps "branch": the nav entry carries parentId/waypointId plus a unique token
            vm.onAction(TimerAction.SetParentLinks("parent", "wp1", "token-1"))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            assertNull(state.parentTimenoteId)

            // the Timer tab is re-entered (saved state restores the same arguments): must be ignored
            vm.onAction(TimerAction.SetParentLinks("parent", "wp1", "token-1"))
            assertNull(state.parentTimenoteId, "an old branch must not be re-applied")
            assertNull(state.parentSessionTitle)

            // a genuinely new branch navigation carries a new token and does apply
            vm.onAction(TimerAction.SetParentLinks("parent", "wp1", "token-2"))
            assertEquals("parent", state.parentTimenoteId)
        }
    }

    @Test fun lastTimenoteLabelFollowsDeletions() = runAppTest {
        timerTest {
            // real sessions always have timeline events, which is what froze the old label
            val startEvent = com.oblutack.timenote.feature_timer.domain.TimelineEvent("e", "Session Started", "00:00:00", EventType.START)
            sessions.saveTimenote(
                com.oblutack.timenote.testutil.testNote("older", createdAt = 1_000).copy(title = "Older", duration = "00:01:00", timelineEvents = listOf(startEvent))
            )
            sessions.saveTimenote(
                com.oblutack.timenote.testutil.testNote("newer", createdAt = 2_000).copy(title = "Newer", duration = "00:02:00", timelineEvents = listOf(startEvent))
            )
            assertEquals("Newer", state.lastSessionTitle)

            sessions.deleteTimenote("newer")
            assertEquals("Older", state.lastSessionTitle)
            assertEquals("00:01:00", state.displayTime)

            sessions.deleteTimenote("older")
            assertEquals("", state.lastSessionTitle)
            assertEquals("00:00:00", state.displayTime)
            assertTrue(state.timelineEvents.isEmpty())
        }
    }

    @Test fun deletingTheJustFinishedSessionClearsTheLabel() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            assertEquals("Untitled session", state.lastSessionTitle)

            sessions.deleteTimenote(sessions.timenotes.value.single().id)
            assertEquals("", state.lastSessionTitle)
            assertTrue(state.timelineEvents.isEmpty())
        }
    }

    // --- restoring a session after the app was killed ---

    private fun backup(
        folderId: String? = null,
        categoryIds: List<String> = emptyList(),
        paused: Boolean = false
    ) = Json { encodeDefaults = true }.encodeToString(
        ActiveSessionBackup(
            sessionTitle = "Deep work",
            startTimeMillis = BASE - 30_000,
            totalPauseMillis = 0,
            lastPauseStartTimeMillis = if (paused) BASE - 10_000 else null,
            isPaused = paused,
            timelineEvents = emptyList(),
            selectedFolderId = folderId,
            selectedCategoryIds = categoryIds
        )
    )

    @Test fun restoredSessionKeepsRunningFromTheOriginalStart() = runAppTest {
        timerTest {
            settings.saveActiveSession(backup())
            assertTrue(state.isRunning)
            assertEquals("Deep work", state.sessionTitle)
            assertEquals(1, service.startCalls, "the foreground service is restarted")

            advance(1_000)
            assertEquals("00:00:31", state.displayTime)
        }
    }

    @Test fun restoredPausedSessionStaysPaused() = runAppTest {
        timerTest {
            settings.saveActiveSession(backup(paused = true))
            assertTrue(state.isPaused)
            advance(5_000)
            assertEquals("00:00:20", state.displayTime, "frozen at the moment it was paused")
        }
    }

    @Test fun restoredSessionBringsBackFolderAndTags() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("writing"))
            sessions.saveTag(testTag("focus"))
            settings.saveActiveSession(backup(folderId = "writing", categoryIds = listOf("focus")))

            assertEquals("writing", state.selectedFolder?.id)
            assertEquals(listOf("focus"), state.selectedCategories.map { it.id })
        }
    }

    @Test fun restoredFolderAndTagsAreAppliedWhenTheyLoadLater() = runAppTest {
        timerTest {
            settings.saveActiveSession(backup(folderId = "late-folder", categoryIds = listOf("late-tag")))
            assertNull(state.selectedFolder)

            sessions.saveFolder(testFolder("late-folder"))
            sessions.saveTag(testTag("late-tag"))

            assertEquals("late-folder", state.selectedFolder?.id)
            assertEquals(listOf("late-tag"), state.selectedCategories.map { it.id })
        }
    }

    @Test fun corruptedBackupIsDiscardedInsteadOfCrashing() = runAppTest {
        timerTest {
            settings.saveActiveSession("this is not json")
            assertFalse(state.isRunning)
            assertNull(settings.activeSessionBackupFlow.first())
        }
    }

    // --- a widget, the tile or a shortcut that starts the app ---

    @Test fun waitingForTheStoredSessionKeepsAStartFromOverwritingIt() = runAppTest {
        val inner = FakeDataStore()
        SettingsRepository(inner).saveActiveSession(backup())
        val env = Env(this)
        val vm = TimerViewModel(
            env.sessions, SettingsRepository(SlowStartDataStore(inner, 500)), env.service, env.recorder, env.audioFiles, env.commands, env.clock, env.silencer
        )
        try {
            var ready = false
            backgroundScope.launch { vm.awaitReady(); ready = true }
            env.advance(100)
            assertFalse(ready)
            vm.onAction(TimerAction.Start) // a quick tap on Start before the session is back
            env.advance(1_000)
            assertTrue(ready)
            vm.onAction(TimerAction.Start)
            assertEquals("Deep work", vm.state.value.sessionTitle, "the session that was running is still the one that runs")
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun aStartWhileTheSummaryIsOpenSavesTheEndedSessionFirst() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateSessionTitle("First"))
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.End)
            assertNotNull(state.summary)
            vm.onAction(TimerAction.Start)
            assertTrue(state.isRunning)
            assertEquals(listOf("First"), sessions.timenotes.value.map { it.title })
        }
    }

    @Test fun theSavedEndIsWhenEndWasPressedNotWhenTheSummaryClosed() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            vm.onAction(TimerAction.End)
            advance(600_000)
            vm.onAction(TimerAction.SaveSession)
            assertEquals(BASE + 60_000, sessions.timenotes.value.single().createdAt)
        }
    }

    @Test fun endingWhileRecordingOrTypingKeepsBoth() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.StartVoiceMemo)
            vm.onAction(TimerAction.UpdateComposerText("half a thought"))
            advance(5_000)
            vm.onAction(TimerAction.End)
            assertFalse(state.isRecordingVoiceMemo)
            vm.onAction(TimerAction.SaveSession)
            val events = sessions.timenotes.value.single().timelineEvents
            assertEquals(1, events.count { it.audioPath != null })
            assertEquals(1, events.count { "half a thought" in it.title })
        }
    }

    @Test fun aNewTagAfterACancelledEditDoesNotReplaceTheEditedOne() = runAppTest {
        timerTest {
            sessions.saveTag(testTag("focus"))
            vm.onAction(TimerAction.EditTag(sessions.tags.value.single { it.id == "focus" }))
            vm.onAction(TimerAction.CloseCreateTagDialog)
            vm.onAction(TimerAction.OpenCreateTagDialog)
            vm.onAction(TimerAction.UpdateNewTagName("Reading"))
            vm.onAction(TimerAction.SaveNewTag)
            val names = sessions.tags.value.map { it.name }
            assertTrue("Reading" in names && testTag("focus").name in names, names.toString())
        }
    }

    @Test fun aRunningSessionIsNotTurnedIntoABranch() = runAppTest {
        timerTest {
            sessions.saveTimenote(com.oblutack.timenote.testutil.testNote("old"))
            val said = mutableListOf<String>()
            scope.backgroundScope.launch { vm.notices.collect { said += it } }
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.SetParentLinks("old", "w", "t1"))
            assertNull(state.parentTimenoteId)
            assertEquals(listOf(com.oblutack.timenote.feature_timer.presentation.ALREADY_RUNNING), said)
        }
    }

    @Test fun thePlanIsUsedUpWhenItsSessionStarts() = runAppTest {
        timerTest {
            val used = mutableListOf<Int>()
            scope.backgroundScope.launch { vm.planStarted.collect { used += it } }
            vm.onAction(TimerAction.ApplyTemplate(gymTemplate(), planDay = 20_000))
            assertTrue(used.isEmpty(), "only filled in so far")
            vm.onAction(TimerAction.Start)
            assertEquals(listOf(20_000), used)
            assertNull(state.planDay)
        }
    }

    // --- starting from a folder (B7) ---

    @Test fun startSessionInAFolderSelectsThatFolder() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("thesis"))
            vm.onAction(TimerAction.PrepareInFolder("thesis", "t1"))
            assertEquals("thesis", state.selectedFolder?.id)
        }
    }

    @Test fun theFolderIsOnlyAppliedOncePerNavigation() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("thesis"))
            vm.onAction(TimerAction.PrepareInFolder("thesis", "t1"))
            vm.onAction(TimerAction.SelectFolder(sessions.folders.value.single())) // the user unselects it
            assertNull(state.selectedFolder)

            vm.onAction(TimerAction.PrepareInFolder("thesis", "t1")) // the same navigation delivered again (rotation, tab)
            assertNull(state.selectedFolder, "an old navigation must not undo the user's choice")

            vm.onAction(TimerAction.PrepareInFolder("thesis", "t2")) // a new tap on "Start Session"
            assertEquals("thesis", state.selectedFolder?.id)
        }
    }

    @Test fun aRunningSessionKeepsItsFolder() = runAppTest {
        timerTest {
            sessions.saveFolder(testFolder("thesis")); sessions.saveFolder(testFolder("gym"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.SelectFolder(sessions.folders.value.first { it.id == "gym" }))
            vm.onAction(TimerAction.PrepareInFolder("thesis", "t1"))
            assertEquals("gym", state.selectedFolder?.id)
        }
    }

    @Test fun aFolderThatLoadsLaterIsStillSelected() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.PrepareInFolder("late", "t1"))
            assertNull(state.selectedFolder)
            sessions.saveFolder(testFolder("late"))
            assertEquals("late", state.selectedFolder?.id)
        }
    }

    // --- the quick note sheet keeps what was typed (B1) ---

    @Test fun closingTheNoteSheetWithoutChoosingKeepsTheDraft() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("half a thought"))

            vm.onAction(TimerAction.DismissAddNoteDialog) // swipe down, tap outside, Back

            assertFalse(state.isAddNoteDialogOpen)
            assertEquals("half a thought", state.dialogNoteText)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            assertEquals("half a thought", state.dialogNoteText, "it is there when the sheet opens again")
        }
    }

    @Test fun cancellingTheNoteSheetThrowsTheDraftAway() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("never mind"))
            vm.onAction(TimerAction.CloseAddNoteDialog)
            assertEquals("", state.dialogNoteText)
        }
    }

    // --- Do Not Disturb during a session (F32) ---

    @Test fun aSessionSilencesNotificationsWhenThePersonAskedForItAndEndingBringsThemBack() = runAppTest {
        timerTest {
            settings.setSilenceDuringSessions(true)
            vm.onAction(TimerAction.Start)
            advance(10_000)
            assertEquals(com.oblutack.timenote.core.DndLevel.Priority, dnd.current)

            vm.onAction(TimerAction.Pause)
            advance(5_000)
            assertEquals(com.oblutack.timenote.core.DndLevel.Priority, dnd.current, "a pause does not let notifications through")
            vm.onAction(TimerAction.Resume)

            vm.onAction(TimerAction.End)
            advance(0)
            assertEquals(com.oblutack.timenote.core.DndLevel.Off, dnd.current, "off as soon as the session ends, before the summary is closed")
        }
    }

    @Test fun withTheSettingOffASessionLeavesDoNotDisturbAlone() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.End)
            advance(0)
            assertTrue(dnd.changes.isEmpty())
        }
    }

    @Test fun keepingGoingAfterEndSilencesAgain() = runAppTest {
        timerTest {
            settings.setSilenceDuringSessions(true)
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.End)
            advance(0)
            assertEquals(com.oblutack.timenote.core.DndLevel.Off, dnd.current)

            vm.onAction(TimerAction.KeepGoing)
            advance(0)
            assertEquals(com.oblutack.timenote.core.DndLevel.Priority, dnd.current)
        }
    }

    @Test fun discardingAnEndedSessionLeavesDoNotDisturbOff() = runAppTest {
        timerTest {
            settings.setSilenceDuringSessions(true)
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.DiscardSession)
            advance(0)
            assertEquals(com.oblutack.timenote.core.DndLevel.Off, dnd.current)
        }
    }

    @Test fun doNotDisturbLeftOnByAKilledSessionIsSwitchedOffAtTheNextStart() = runAppTest {
        timerTest {
            // the app was killed in a session with the setting on: marker and filter are still there, no session is running
            settings.setSilenceDuringSessions(true)
            settings.setDndSetBySession(true)
            dnd.current = com.oblutack.timenote.core.DndLevel.Priority

            vm // the screen opens
            advance(0)

            assertEquals(com.oblutack.timenote.core.DndLevel.Off, dnd.current)
            assertFalse(settings.dndSetBySessionFlow.first())
        }
    }

    @Test fun aSessionThatSurvivesTheAppBeingKilledKeepsDoNotDisturbOn() = runAppTest {
        timerTest {
            settings.setSilenceDuringSessions(true)
            vm.onAction(TimerAction.Start)
            advance(10_000)
            assertEquals(com.oblutack.timenote.core.DndLevel.Priority, dnd.current)

            // a new view model on the same stored data: the running session is restored, and it must not lift Do Not Disturb
            val reborn = TimerViewModel(sessions, settings, service, recorder, audioFiles, MutableSharedFlow(extraBufferCapacity = 1), clock, silencer)
            advance(0)
            assertTrue(reborn.state.value.isRunning)
            assertEquals(com.oblutack.timenote.core.DndLevel.Priority, dnd.current)
            reborn.viewModelScope.cancel()
        }
    }

    // --- Something shared from another app (F29) ---

    @Test fun sharedTextDuringASessionOpensTheNoteSheetFilledIn() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.ReceiveShared("[A page](https://example.com)"))
            advance(0)

            assertTrue(state.isAddNoteDialogOpen)
            assertEquals("[A page](https://example.com)", state.dialogNoteText)
            assertEquals(1, state.timelineEvents.size, "nothing is added until the person saves")

            vm.onAction(TimerAction.SaveNote)
            assertEquals("Note: [A page](https://example.com)", state.timelineEvents.first().title)
        }
    }

    @Test fun sharedTextIsAddedToANoteThatIsBeingTyped() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.OpenAddNoteDialog)
            vm.onAction(TimerAction.UpdateDialogNoteText("idea:"))
            vm.onAction(TimerAction.ReceiveShared("https://example.com"))
            advance(0)
            assertEquals("idea:\nhttps://example.com", state.dialogNoteText)
        }
    }

    @Test fun sharedTextWhileNoSessionRunsAsksBeforeStartingAnything() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.ReceiveShared("call the bank"))
            advance(0)

            assertEquals("call the bank", state.sharedStart)
            assertFalse(state.isRunning)
            assertEquals(0, service.startCalls)

            vm.onAction(TimerAction.StartWithShared)
            assertTrue(state.isRunning)
            assertNull(state.sharedStart)
            assertEquals(listOf("Note: call the bank", "Session Started"), state.timelineEvents.map { it.title })
            assertEquals(1, service.startCalls)
        }
    }

    @Test fun cancellingTheSharedStartLeavesNothingBehind() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.ReceiveShared("call the bank"))
            advance(0)
            vm.onAction(TimerAction.DismissShared)
            assertNull(state.sharedStart)
            assertFalse(state.isRunning)
            assertTrue(state.timelineEvents.isEmpty())
        }
    }

    @Test fun sharedTextWhileASummaryIsOpenWaitsUntilTheSessionIsSaved() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            vm.onAction(TimerAction.End)
            assertNotNull(state.summary)

            vm.onAction(TimerAction.ReceiveShared("late idea"))
            advance(0)
            assertNotNull(state.summary, "the ended session is still waiting to be saved")
            assertNull(state.sharedStart, "nothing is offered on top of the summary")

            vm.onAction(TimerAction.SaveSession)
            advance(0)
            assertNull(state.summary)
            assertEquals("late idea", state.sharedStart, "now no session runs: asked whether to start one with it")
            assertFalse(state.isRunning)
        }
    }

    @Test fun aShareThatOpensTheAppWhileASessionWasRunningBeforeItWasKilledJoinsThatSession() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10_000)
            // the app was killed and is opened by the share: the new view model must first find the stored session
            val slowSettings = SettingsRepository(SlowStartDataStore(store, 500))
            val reborn = TimerViewModel(sessions, slowSettings, service, recorder, audioFiles, MutableSharedFlow(extraBufferCapacity = 1), clock, silencer)
            reborn.onAction(TimerAction.ReceiveShared("from the browser"))
            advance(0)
            assertNull(reborn.state.value.sharedStart, "the stored session has not been read yet: nothing is decided")
            advance(1_000)

            assertTrue(reborn.state.value.isRunning)
            assertNull(reborn.state.value.sharedStart, "not offered as a new session: one is running")
            assertTrue(reborn.state.value.isAddNoteDialogOpen)
            assertEquals("from the browser", reborn.state.value.dialogNoteText)
            reborn.viewModelScope.cancel()
        }
    }

    // --- the note bar (F7) ---

    @Test fun aNoteSentFromTheBarIsOnTheTimelineAndTheBarIsReadyForTheNext() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateComposerText("  call the bank  "))
            vm.onAction(TimerAction.SendComposerNote)
            val note = state.timelineEvents.first()
            assertEquals("Note: call the bank", note.title)
            assertEquals(EventType.NOTE, note.type)
            assertNull(note.label)
            assertEquals("", state.composerText)
        }
    }

    @Test fun aChosenLabelIsKeptOnTheNoteGivesItsColourAndResets() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateComposerText("try a ring buffer"))
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.IDEA))
            vm.onAction(TimerAction.SendComposerNote)
            val note = state.timelineEvents.first()
            assertEquals(NoteLabel.IDEA, note.label)
            assertEquals(noteLabelColor(NoteLabel.IDEA), note.color)
            assertNull(state.composerLabel, "the next note starts without a label")
        }
    }

    @Test fun pickingTheChosenLabelAgainTakesItOff() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.BLOCKER))
            assertEquals(NoteLabel.BLOCKER, state.composerLabel)
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.QUESTION))
            assertEquals(NoteLabel.QUESTION, state.composerLabel, "another label replaces it")
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.QUESTION))
            assertNull(state.composerLabel)
        }
    }

    @Test fun theBarIgnoresBlankTextAndAnIdleTimer() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateComposerText("idle note"))
            vm.onAction(TimerAction.SendComposerNote)
            assertTrue(state.timelineEvents.isEmpty(), "nothing is added while no session runs")
            vm.onAction(TimerAction.Start)
            val before = state.timelineEvents.size
            vm.onAction(TimerAction.UpdateComposerText("   "))
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.DONE))
            vm.onAction(TimerAction.SendComposerNote)
            assertEquals(before, state.timelineEvents.size)
            assertEquals(NoteLabel.DONE, state.composerLabel, "a refused send keeps the label")
        }
    }

    @Test fun editingALabelledNoteKeepsItsLabel() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateComposerText("draft"))
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.QUESTION))
            vm.onAction(TimerAction.SendComposerNote)
            val id = state.timelineEvents.first().id
            vm.onAction(TimerAction.EditNote(id))
            vm.onAction(TimerAction.UpdateDialogNoteText("final"))
            vm.onAction(TimerAction.SaveNote)
            val edited = state.timelineEvents.first { it.id == id }
            assertEquals("Note: final", edited.title)
            assertEquals(NoteLabel.QUESTION, edited.label)
        }
    }

    @Test fun aLabelledNoteSurvivesTheAppBeingKilled() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateComposerText("stuck on auth"))
            vm.onAction(TimerAction.ToggleComposerLabel(NoteLabel.BLOCKER))
            vm.onAction(TimerAction.SendComposerNote)
            runCurrent()
            val saved = settings.activeSessionBackupFlow.first()
            assertTrue(saved != null && saved.contains("BLOCKER"), "the backup of the running session carries the label")
        }
    }

    // --- continuing a session (F11) ---

    private suspend fun Env.savedSession(id: String = "old", title: String = "Thesis", description: String = "- [x] intro\n- [ ] chapter 3\n- [ ] references", tagIds: List<String> = listOf("focus"), folderId: String? = "writing") {
        sessions.saveFolder(testFolder("writing"))
        sessions.saveTag(testTag("focus", "Focus"))
        sessions.saveTimenote(
            com.oblutack.timenote.testutil.testNote(id, title = title, createdAt = 1_000L).copy(
                description = description, folderId = folderId, tags = sessions.tags.value.filter { it.id in tagIds }
            )
        )
        vm
        advance(0)
    }

    @Test fun continuingFillsInTheTitleFolderTagsAndTheOpenItems() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.UpdateSessionTitle("something else"))
            vm.onAction(TimerAction.Continue("old"))
            assertEquals("Thesis", state.sessionTitle)
            assertEquals("writing", state.selectedFolder?.id)
            assertEquals(listOf("focus"), state.selectedCategories.map { it.id })
            assertEquals("old", state.continuesId)
            assertEquals("Thesis", state.continuesTitle)
            assertFalse(state.isRunning, "continue prepares, the person starts it")
        }
    }

    @Test fun theContinuationIsSavedWithItsLinkAndTheOpenItems() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.Continue("old"))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.first { it.id != "old" }
            assertEquals("old", saved.continuesId)
            assertEquals("- [ ] chapter 3\n- [ ] references", saved.description)
            assertEquals("- [x] intro\n- [ ] chapter 3\n- [ ] references", sessions.getTimenoteById("old")?.description, "the old session is untouched")
            assertNull(state.continuesId, "the next session is not a continuation")
            assertEquals("", state.carriedDescription)
        }
    }

    private fun gymTemplate() = com.oblutack.timenote.feature_timer.domain.SessionTemplate(
        "t1", "Gym: legs", "Legs", "writing", listOf("focus", "gone-tag"), 50, "- [ ] warm up\n- [ ] squats", 1L
    )

    @Test fun aTemplateFillsTheIdleTimerWithoutStartingIt() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.ApplyTemplate(gymTemplate()))
            assertFalse(state.isRunning)
            assertEquals("Legs", state.sessionTitle)
            assertEquals("writing", state.selectedFolder?.id)
            assertEquals(listOf("focus"), state.selectedCategories.map { it.id }, "a tag that is gone is skipped")
            assertEquals(50, state.targetMinutes)
            assertEquals("- [ ] warm up\n- [ ] squats", state.carriedDescription)
            assertNull(state.continuesId)
        }
    }

    @Test fun aTemplateChecklistBecomesTheSessionText() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.ApplyTemplate(gymTemplate()))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.first { it.id != "old" }
            assertEquals("- [ ] warm up\n- [ ] squats", saved.description)
            assertEquals("Legs", saved.title)
            assertNull(saved.continuesId)
            assertEquals("", state.carriedDescription)
        }
    }

    @Test fun aTemplateReplacesAContinuationAndIsIgnoredWhileRunning() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.Continue("old"))
            vm.onAction(TimerAction.ApplyTemplate(gymTemplate()))
            assertNull(state.continuesId)
            assertNull(state.continuesTitle)
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.ApplyTemplate(gymTemplate().copy(title = "Other")))
            assertEquals("Legs", state.sessionTitle, "a running session is not changed by a template")
        }
    }

    @Test fun anInboxNoteCanStartASessionAsItsFirstNote() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.StartWithNote("call Sam"))
            assertTrue(state.isRunning)
            assertEquals(listOf("Note: call Sam"), state.timelineEvents.filter { it.type == com.oblutack.timenote.feature_timer.domain.EventType.NOTE }.map { it.title })
            vm.onAction(TimerAction.StartWithNote("ignored"))
            assertEquals(1, state.timelineEvents.count { it.type == com.oblutack.timenote.feature_timer.domain.EventType.NOTE }, "a running session is not restarted")
        }
    }

    @Test fun anInboxNoteIsAddedToTheRunningSessionOnly() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.AddNoteText("too early"))
            assertTrue(state.timelineEvents.none { it.title.contains("too early") })
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.AddNoteText("  buy milk "))
            assertTrue(state.timelineEvents.any { it.title == "Note: buy milk" })
        }
    }

    @Test fun startContinuationStartsTheTimerInOneStep() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.StartContinuation("old"))
            assertTrue(state.isRunning)
            assertEquals("old", state.continuesId)
            assertEquals("Thesis", state.sessionTitle)
        }
    }

    @Test fun aSessionThatIsGoneCannotBeContinued() = runAppTest {
        timerTest {
            savedSession()
            sessions.deleteTimenote("old")
            advance(0)
            vm.onAction(TimerAction.StartContinuation("old"))
            vm.onAction(TimerAction.StartContinuation("never-existed"))
            assertFalse(state.isRunning)
            assertNull(state.continuesId)
        }
    }

    @Test fun continuingIsIgnoredWhileASessionRuns() = runAppTest {
        timerTest {
            savedSession(title = "Thesis")
            vm.onAction(TimerAction.UpdateSessionTitle("Live one"))
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.Continue("old"))
            assertEquals("Live one", state.sessionTitle)
            assertNull(state.continuesId)
        }
    }

    @Test fun continuingDropsABranchThatWasWaiting() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.SetParentLinks("old", "wp1"))
            vm.onAction(TimerAction.Continue("old"))
            assertNull(state.parentTimenoteId)
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.first { it.id != "old" }
            assertNull(saved.parentTimenoteId, "a session has one origin")
            assertEquals("old", saved.continuesId)
        }
    }

    @Test fun theLinkCanBeLetGoBeforeStarting() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.Continue("old"))
            vm.onAction(TimerAction.ClearContinuation)
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.first { it.id != "old" }
            assertNull(saved.continuesId)
            assertEquals("", saved.description)
        }
    }

    @Test fun theLinkSurvivesTheAppBeingKilledMidSession() = runAppTest {
        timerTest {
            savedSession()
            vm.onAction(TimerAction.StartContinuation("old"))
            runCurrent()
            val backup = settings.activeSessionBackupFlow.first()
            assertTrue(backup != null && backup.contains("\"old\"") && backup.contains("chapter 3"), backup)
        }
    }

    @Test fun theChipsFollowTheSavedSessions() = runAppTest {
        timerTest {
            savedSession()
            assertEquals(listOf("old"), state.continueChips.map { it.id })
        }
    }

    // --- intention, rating and reflection (F28, F9) ---

    private suspend fun Env.endAndSave(seconds: Long = 5_000) {
        vm.onAction(TimerAction.Start)
        advance(seconds)
        vm.onAction(TimerAction.End)
        vm.onAction(TimerAction.SaveSession)
    }

    @Test fun theIntentionAndTheAnswersAreSavedWithTheSession() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateIntention("  Finish chapter 3 "))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SetReviewOutcome(com.oblutack.timenote.feature_history.domain.IntentionOutcome.PARTLY))
            vm.onAction(TimerAction.SetReviewRating(4))
            vm.onAction(TimerAction.UpdateReviewReflection(" got distracted "))
            vm.onAction(TimerAction.SaveSession)
            val saved = sessions.timenotes.value.single()
            assertEquals("Finish chapter 3", saved.intention)
            assertEquals(com.oblutack.timenote.feature_history.domain.IntentionOutcome.PARTLY, saved.intentionOutcome)
            assertEquals(4, saved.rating)
            assertEquals("got distracted", saved.reflection)
            assertEquals("", state.intention, "the next session starts without it")
            assertNull(state.reviewRating)
            assertEquals("", state.reviewReflection)
        }
    }

    @Test fun savingWithNothingFilledInStoresNoReview() = runAppTest {
        timerTest {
            endAndSave()
            val saved = sessions.timenotes.value.single()
            assertNull(saved.intention); assertNull(saved.intentionOutcome); assertNull(saved.rating); assertNull(saved.reflection)
        }
    }

    @Test fun anAnswerToDidYouIsDroppedWhenThereWasNoIntention() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SetReviewOutcome(com.oblutack.timenote.feature_history.domain.IntentionOutcome.YES))
            vm.onAction(TimerAction.SaveSession)
            assertNull(sessions.timenotes.value.single().intentionOutcome)
        }
    }

    @Test fun pickingTheChosenAnswerOrStarAgainClearsIt() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetReviewRating(3))
            vm.onAction(TimerAction.SetReviewRating(3))
            assertNull(state.reviewRating)
            vm.onAction(TimerAction.SetReviewRating(2))
            vm.onAction(TimerAction.SetReviewRating(5))
            assertEquals(5, state.reviewRating)
            val yes = com.oblutack.timenote.feature_history.domain.IntentionOutcome.YES
            vm.onAction(TimerAction.SetReviewOutcome(yes))
            vm.onAction(TimerAction.SetReviewOutcome(yes))
            assertNull(state.reviewOutcome)
        }
    }

    @Test fun theIntentionCanBeChangedWhileTheSessionRunsAndSurvivesAKill() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            vm.onAction(TimerAction.UpdateIntention("Plan the week"))
            runCurrent()
            val backup = settings.activeSessionBackupFlow.first()
            assertTrue(backup != null && backup.contains("Plan the week"), backup)
        }
    }

    @Test fun discardingTheSessionDropsTheIntentionAndTheAnswers() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateIntention("x"))
            vm.onAction(TimerAction.Start)
            advance(1_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.SetReviewRating(5))
            vm.onAction(TimerAction.DiscardSession)
            assertEquals("", state.intention)
            assertNull(state.reviewRating)
            assertTrue(sessions.timenotes.value.isEmpty())
        }
    }

    // --- energy (I11) ---

    @Test fun theEnergyPickedBeforeStartingIsSavedWithTheSessionAndNotCarriedOver() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetEnergy(4))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            assertEquals(4, state.energy, "starting keeps it")
            endAndSave()
            assertEquals(4, sessions.timenotes.value.single().energy)
            assertNull(state.energy, "the next session asks again")
        }
    }

    @Test fun pickingTheChosenEnergyAgainClearsItAndAnOutOfRangeLevelIsIgnored() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetEnergy(2))
            vm.onAction(TimerAction.SetEnergy(2))
            assertNull(state.energy)
            vm.onAction(TimerAction.SetEnergy(9))
            assertNull(state.energy)
            endAndSave()
            assertNull(sessions.timenotes.value.single().energy, "no energy picked: none stored")
        }
    }

    @Test fun theEnergySurvivesTheAppBeingKilledAndDiscardingDropsIt() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetEnergy(5))
            vm.onAction(TimerAction.Start)
            runCurrent()
            val backup = settings.activeSessionBackupFlow.first()
            assertTrue(backup != null && backup.contains("\"energy\":5"), backup)
            advance(1_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.DiscardSession)
            assertNull(state.energy)
        }
    }

    // --- break coach (C13) ---

    @Test fun aBreakAfterShortWorkIsFiveMinutesAndAsksForTheNoteAtItsEnd() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateSessionTitle("Write chapter"))
            vm.onAction(TimerAction.Start)
            advance(20 * 60_000L)
            vm.onAction(TimerAction.Pause)
            assertEquals(5, state.breakTargetMinutes)
            assertFalse(state.breakReached)
            assertEquals(listOf(BlockEndExpect(5 * 60_000L, "Write chapter", 5)), service.scheduledBreakEnds.map { BlockEndExpect(it.delayMillis, it.title, it.minutes) })
        }
    }

    @Test fun theBreakGrowsAfterLongerWork() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(55 * 60_000L)
            vm.onAction(TimerAction.Pause)
            assertEquals(10, state.breakTargetMinutes)
            vm.onAction(TimerAction.Resume)
            advance(95 * 60_000L)
            vm.onAction(TimerAction.Pause)
            assertEquals(15, state.breakTargetMinutes)
        }
    }

    @Test fun theNextBreakIsSizedByTheWorkSinceTheLastOneNotTheWholeSession() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(95 * 60_000L)
            vm.onAction(TimerAction.Pause)
            assertEquals(15, state.breakTargetMinutes)
            vm.onAction(TimerAction.Resume)
            advance(10 * 60_000L)
            vm.onAction(TimerAction.Pause)
            assertEquals(5, state.breakTargetMinutes, "only 10 minutes of work since the last break")
        }
    }

    @Test fun whenTheBreakIsOverTheScreenBuzzesOnceAndTheNotificationShows() = runAppTest {
        timerTest {
            var buzzes = 0
            val job = scope.backgroundScope.launch { vm.breakEnded.collect { buzzes++ } }
            vm.onAction(TimerAction.UpdateSessionTitle("Write"))
            vm.onAction(TimerAction.Start)
            advance(10 * 60_000L)
            vm.onAction(TimerAction.Pause)
            advance(5 * 60_000L - 2_000L)
            assertEquals(0, buzzes)
            assertFalse(state.breakReached)
            advance(3_000L)
            assertTrue(state.breakReached)
            assertEquals(1, buzzes)
            assertEquals(listOf("Write" to 5), service.announcedBreaks)
            advance(120_000L)
            assertEquals(1, buzzes, "only once")
            assertTrue(state.isPaused, "nothing resumes by itself")
            job.cancel()
        }
    }

    @Test fun resumingTakesTheBreakNoteBackAndClearsTheCoach() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10 * 60_000L)
            vm.onAction(TimerAction.Pause)
            val cancelsBefore = service.cancelBreakCalls
            vm.onAction(TimerAction.Resume)
            assertEquals(cancelsBefore + 1, service.cancelBreakCalls)
            assertNull(state.breakTargetMinutes)
            assertNull(state.breakSuggestion)
            assertFalse(state.breakReached)
        }
    }

    @Test fun endingTheSessionOnABreakTakesTheNoteBack() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000L)
            vm.onAction(TimerAction.Pause)
            val cancelsBefore = service.cancelBreakCalls
            vm.onAction(TimerAction.End)
            assertTrue(service.cancelBreakCalls > cancelsBefore)
        }
    }

    @Test fun eachBreakGetsTheNextSuggestion() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000L)
            vm.onAction(TimerAction.Pause)
            val first = state.breakSuggestion
            assertEquals(com.oblutack.timenote.feature_timer.domain.breakSuggestion(1), first)
            vm.onAction(TimerAction.Resume)
            advance(60_000L)
            vm.onAction(TimerAction.Pause)
            assertEquals(com.oblutack.timenote.feature_timer.domain.breakSuggestion(2), state.breakSuggestion)
        }
    }

    @Test fun suggestionsCanBeTurnedOffAndTheCountdownStays() = runAppTest {
        timerTest {
            settings.setBreakSuggestions(false)
            advance(1)
            vm.onAction(TimerAction.Start)
            advance(60_000L)
            vm.onAction(TimerAction.Pause)
            assertNull(state.breakSuggestion)
            assertEquals(5, state.breakTargetMinutes)
        }
    }

    @Test fun theCoachCanBeTurnedOffCompletely() = runAppTest {
        timerTest {
            settings.setBreakCoach(false)
            advance(1)
            vm.onAction(TimerAction.Start)
            advance(60 * 60_000L)
            vm.onAction(TimerAction.Pause)
            assertNull(state.breakTargetMinutes)
            assertTrue(service.scheduledBreakEnds.isEmpty())
            advance(20 * 60_000L)
            assertTrue(service.announcedBreaks.isEmpty())
        }
    }

    // --- focus blocks (F12) ---

    @Test fun aChosenBlockSchedulesTheChimeWhenTheSessionStarts() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(25))
            assertEquals(25, state.targetMinutes)
            assertTrue(service.scheduledBlockEnds.isEmpty(), "nothing is scheduled while idle")
            vm.onAction(TimerAction.Start)
            assertEquals(listOf(TimerFakeBlock(25 * 60_000L, "Focus block", 25)), service.scheduledBlockEnds.map { TimerFakeBlock(it.delayMillis, it.title, it.minutes) })
        }
    }

    @Test fun aSessionWithoutABlockSchedulesNothing() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(60_000)
            assertTrue(service.scheduledBlockEnds.isEmpty())
            assertTrue(service.announcedBlocks.isEmpty())
        }
    }

    @Test fun aBreakDoesNotUseTheBlockUpAndTheChimeMovesWithIt() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(25))
            vm.onAction(TimerAction.Start)
            advance(10 * 60_000L)
            val cancelsBefore = service.cancelBlockCalls
            vm.onAction(TimerAction.Pause)
            assertEquals(cancelsBefore + 1, service.cancelBlockCalls, "pausing takes the chime back")
            advance(30 * 60_000L)
            vm.onAction(TimerAction.Resume)
            assertEquals(15 * 60_000L, service.scheduledBlockEnds.last().delayMillis, "15 of the 25 minutes are left")
            advance(14 * 60_000L)
            assertFalse(state.blockReached)
            advance(60_000L)
            assertTrue(state.blockReached)
        }
    }

    @Test fun reachingTheBlockBuzzesAndAnnouncesOnceAndTheTimerKeepsRunning() = runAppTest {
        timerTest {
            var buzzes = 0
            val job = scope.backgroundScope.launch { vm.blockEnded.collect { buzzes++ } }
            vm.onAction(TimerAction.SetFocusTarget(1))
            vm.onAction(TimerAction.Start)
            advance(59_000)
            assertEquals(0, buzzes)
            advance(2_000)
            assertTrue(state.blockReached)
            assertEquals(1, buzzes)
            assertEquals(listOf("Focus block" to 1), service.announcedBlocks)
            advance(120_000)
            assertEquals(1, buzzes, "only once")
            assertEquals(1, service.announcedBlocks.size)
            assertTrue(state.isRunning && !state.isPaused, "nothing stops by itself: the session goes into overtime")
            assertEquals(181L, state.activeSeconds)
            job.cancel()
        }
    }

    @Test fun theSessionTitleIsInTheNotification() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.UpdateSessionTitle("Write chapter"))
            vm.onAction(TimerAction.SetFocusTarget(1))
            vm.onAction(TimerAction.Start)
            advance(61_000)
            assertEquals(listOf("Write chapter" to 1), service.announcedBlocks)
        }
    }

    @Test fun pickingTheChosenLengthAgainClearsItAndAnUnusableOneToo() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(50))
            vm.onAction(TimerAction.SetFocusTarget(50))
            assertNull(state.targetMinutes)
            vm.onAction(TimerAction.SetFocusTarget(90))
            vm.onAction(TimerAction.SetFocusTarget(5000))
            assertNull(state.targetMinutes)
            vm.onAction(TimerAction.SetFocusTarget(37))
            assertEquals(37, state.targetMinutes)
        }
    }

    @Test fun theBlockCanBeChosenOrChangedWhileTheSessionRuns() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.Start)
            advance(10 * 60_000L)
            vm.onAction(TimerAction.SetFocusTarget(25))
            assertEquals(15 * 60_000L, service.scheduledBlockEnds.last().delayMillis, "measured from the time already worked")
            vm.onAction(TimerAction.SetFocusTarget(50))
            assertEquals(40 * 60_000L, service.scheduledBlockEnds.last().delayMillis)
            vm.onAction(TimerAction.SetFocusTarget(5))
            assertTrue(state.blockReached, "a block shorter than what is already done counts as full at once")
            assertTrue(service.announcedBlocks.isEmpty(), "but nothing sounds: the person just chose it")
        }
    }

    @Test fun endingDiscardingAndSavingLeaveNoBlockBehind() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(25))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            assertTrue(service.cancelBlockCalls >= 1, "End takes the chime back")
            vm.onAction(TimerAction.SaveSession)
            assertNull(state.targetMinutes)
            assertFalse(state.blockReached)

            vm.onAction(TimerAction.SetFocusTarget(50))
            vm.onAction(TimerAction.Start)
            advance(5_000)
            vm.onAction(TimerAction.End)
            vm.onAction(TimerAction.DiscardSession)
            assertNull(state.targetMinutes)
        }
    }

    @Test fun keepGoingBringsTheChimeBack() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(25))
            vm.onAction(TimerAction.Start)
            advance(5 * 60_000L)
            vm.onAction(TimerAction.End)
            val before = service.scheduledBlockEnds.size
            vm.onAction(TimerAction.KeepGoing)
            assertEquals(before + 1, service.scheduledBlockEnds.size)
            assertEquals(20 * 60_000L, service.scheduledBlockEnds.last().delayMillis)
        }
    }

    @Test fun theBlockSurvivesTheAppBeingKilled() = runAppTest {
        timerTest {
            vm.onAction(TimerAction.SetFocusTarget(25))
            vm.onAction(TimerAction.Start)
            advance(1_000)
            val saved = settings.activeSessionBackupFlow.first()!!
            assertTrue("\"targetMinutes\":25" in saved.replace(" ", ""), saved)
        }
    }

    @Test fun aRestoredSessionPicksTheBlockUpAgain() = runAppTest {
        timerTest {
            val json = Json { encodeDefaults = true }.encodeToString(
                ActiveSessionBackup(
                    sessionTitle = "Deep work", startTimeMillis = BASE - 10 * 60_000L, totalPauseMillis = 0, lastPauseStartTimeMillis = null,
                    isPaused = false, timelineEvents = emptyList(), selectedFolderId = null, selectedCategoryIds = emptyList(), targetMinutes = 25
                )
            )
            settings.saveActiveSession(json)
            assertEquals(25, state.targetMinutes)
            assertFalse(state.blockReached)
            assertEquals(15 * 60_000L, service.scheduledBlockEnds.single().delayMillis)
        }
    }

    @Test fun aRestoredSessionPastItsBlockIsMarkedFullWithoutAnotherChime() = runAppTest {
        timerTest {
            val json = Json { encodeDefaults = true }.encodeToString(
                ActiveSessionBackup(
                    sessionTitle = "Deep work", startTimeMillis = BASE - 40 * 60_000L, totalPauseMillis = 0, lastPauseStartTimeMillis = null,
                    isPaused = false, timelineEvents = emptyList(), selectedFolderId = null, selectedCategoryIds = emptyList(), targetMinutes = 25
                )
            )
            settings.saveActiveSession(json)
            assertTrue(state.blockReached)
            assertTrue(service.scheduledBlockEnds.isEmpty())
        }
    }
}

private data class TimerFakeBlock(val delayMillis: Long, val title: String, val minutes: Int)

private data class BlockEndExpect(val delayMillis: Long, val title: String, val minutes: Int)

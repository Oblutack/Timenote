package com.oblutack.timenote.feature_timer.presentation

import com.oblutack.timenote.core.SessionSilencer
import com.oblutack.timenote.feature_timer.domain.SessionTemplate
import com.oblutack.timenote.feature_timer.domain.canDeleteWhileRunning
import com.oblutack.timenote.feature_timer.domain.canEditWhileRunning
import com.oblutack.timenote.feature_timer.domain.DeletedWaypoint
import kotlinx.coroutines.flow.asSharedFlow
import com.oblutack.timenote.ui.theme.Palette
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oblutack.timenote.feature_timer.domain.SessionNotification
import com.oblutack.timenote.feature_timer.domain.buildSessionNotification
import com.oblutack.timenote.feature_timer.domain.buildSessionStrip
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.feature_timer.domain.ContinueChip
import com.oblutack.timenote.feature_timer.domain.blockRemainingMillis
import com.oblutack.timenote.feature_timer.domain.cleanFocusBlockMinutes
import com.oblutack.timenote.feature_history.domain.IntentionOutcome
import com.oblutack.timenote.feature_history.domain.MAX_ENERGY
import com.oblutack.timenote.feature_history.domain.forPicking
import com.oblutack.timenote.feature_history.domain.MAX_RATING
import com.oblutack.timenote.feature_history.domain.orNullIfBlank
import com.oblutack.timenote.feature_timer.domain.continueChips
import com.oblutack.timenote.feature_timer.domain.uncheckedItems
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.feature_timer.domain.ActiveSessionBackup
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.oblutack.timenote.core.SessionClock
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.getCurrentTimeMillis
import com.oblutack.timenote.feature_timer.domain.AudioRecorder
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand
import com.oblutack.timenote.feature_timer.domain.breakIsOver
import com.oblutack.timenote.feature_timer.domain.breakRemainingMillis
import com.oblutack.timenote.feature_timer.domain.breakSuggestion
import com.oblutack.timenote.feature_timer.domain.breakTargetMinutes
import com.oblutack.timenote.feature_timer.domain.TimerServiceManager
import kotlinx.coroutines.flow.Flow
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.core.AudioFiles

/** How long after End from the notification the Undo still works (the notification shows it for 5 seconds; a little slack). */
private const val UNDO_END_MILLIS = 8_000L

/** Shown when a start, a branch or a continuation is asked for while a session runs. */
const val ALREADY_RUNNING = "A session is already running. End it first."

/** What the summary shows about a session that just ended. */
data class SessionSummary(val activeSeconds: Int, val pauseSeconds: Int, val noteCount: Int) {
    val totalSeconds: Int get() = activeSeconds + pauseSeconds
}

/** What the "Still working?" sheet says: how long it has run, and how long ago anything was last done in it. */
data class StillWorkingPrompt(val totalSeconds: Int, val sinceLastActivitySeconds: Int) {
    /** Ending at the last activity only makes sense when that was a while ago. */
    val canTrim: Boolean get() = sinceLastActivitySeconds >= com.oblutack.timenote.core.FORGOTTEN_MIN_TRIM_SECONDS
}

data class TimerState(
    val displayTime: String = "00:00:00",
    val currentPauseTime: String = "00:00:00",
    /** The big clock in seconds (frozen while paused) and the break in progress: what the ring draws. */
    val elapsedSeconds: Long = 0,
    val pauseSeconds: Long = 0,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val sessionTitle: String = "",
    val lastSessionTitle: String = "",
    val timelineEvents: List<TimelineEvent> = emptyList(),

    val isAddNoteDialogOpen: Boolean = false,
    /** Set while the note sheet edits an existing note instead of adding one. */
    val editingNoteId: String? = null,
    val dialogNoteText: String = "",
    val dialogNoteColor: Color = Palette.Blue,
    /** The always-visible note bar: what is typed, and the quick label chosen for it. */
    val composerText: String = "",
    val composerLabel: NoteLabel? = null,

    val selectedCategories: List<TimenoteFolder> = emptyList(),
    /** Text another app shared while no session runs: the sheet asks whether to start a session with it as the first note. */
    val sharedStart: String? = null,
    /** Set while the "Still working?" sheet is open (from the reminder notification). */
    val stillWorking: StillWorkingPrompt? = null,
    /** Set while the summary is open: the session has ended but is not saved yet. */
    val summary: SessionSummary? = null,
    val availableTags: List<TimenoteFolder> = emptyList(),

    val isCreateTagDialogOpen: Boolean = false,
    val newTagName: String = "",
    val newTagDescription: String = "",
    val newTagColor: Color = Palette.Blue,
    val isTagMenuExpanded: Boolean = false,
    val isTagsRowVisible: Boolean = false,

    val availableFolders: List<ProjectFolder> = emptyList(),
    val selectedFolder: ProjectFolder? = null,

    val isManageTagsSheetOpen: Boolean = false,
    val tagBeingEditedId: String? = null,

    val parentTimenoteId: String? = null,
    val parentWaypointId: String? = null,

    val parentSessionTitle: String? = null,
    val parentWaypointTitle: String? = null,

    /** The earlier session this one continues (set by "Continue"), its title for the banner, and the description it starts with. */
    val continuesId: String? = null,
    val continuesTitle: String? = null,
    val carriedDescription: String = "",
    /** The day whose planned session ("Next up") filled in the form; the plan is used up when the session starts. */
    val planDay: Int? = null,
    /** The focus block chosen for the session (minutes), and whether its time is already full. Null target means no block. */
    val targetMinutes: Int? = null,
    val blockReached: Boolean = false,
    /** Break coach: how long this break should be (minutes), whether it is over, and the one line of advice. Null target: no coach. */
    val breakTargetMinutes: Int? = null,
    val breakReached: Boolean = false,
    val breakSuggestion: String? = null,
    /** Time worked so far, in seconds (breaks not counted): what a focus block is measured by. */
    val activeSeconds: Long = 0,
    /** "What do I want to get done?": typed before starting (or during), saved with the session. */
    val intention: String = "",
    /** How energetic the person feels at the start (1 to 5), picked before the session; saved with it. */
    val energy: Int? = null,
    /** The answers on the summary: did the intention happen, the 1 to 5 rating, one line of reflection. */
    val reviewOutcome: IntentionOutcome? = null,
    val reviewRating: Int? = null,
    val reviewReflection: String = "",
    /** Recent sessions offered as "Continue" chips while idle. */
    val continueChips: List<ContinueChip> = emptyList(),

    val isRecordingVoiceMemo: Boolean = false,
    val voiceMemoDuration: String = "00:00",
    /** True briefly after a voice memo could not start (e.g. no microphone permission). */
    val voiceMemoUnavailable: Boolean = false,

    )

class TimerViewModel(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    private val timerServiceManager: TimerServiceManager,
    private val audioRecorder: AudioRecorder,
    private val audioFiles: AudioFiles,
    private val serviceCommands: Flow<TimerServiceCommand>,
    private val now: () -> Long = ::getCurrentTimeMillis,
    /** Turns Do Not Disturb on while a session runs (when the person chose that); null where the phone has none. */
    private val silencer: SessionSilencer? = null
) : ViewModel() {

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private var timerJob: Job? = null

    // --- ABSOLUTE TIME TRACKING ---
    private val clock = SessionClock()

    // Prevents restoring the backup multiple times in a row
    private var hasRestoredBackup = false

    // Do Not Disturb left on by a session that was killed is switched off once, at the first look at the backup
    private var checkedLeftoverSilence = false

    private var frozenActiveSeconds = 0
    private var frozenPauseSeconds = 0
    // When End was pressed: "Keep going" counts the time since then as a break
    private var endedAtMillis = 0L

    /** The session that End from the notification just saved, kept for a few seconds so Undo can bring it back. */
    private class UndoableEnd(val backupJson: String, val savedId: String, val endedAtMillis: Long)
    private var undoableEnd: UndoableEnd? = null

    // Folder/tag ids from a restored backup. The repository flows may not have emitted yet
    // when the backup is read, so these are resolved whenever the flows deliver data.
    private var pendingRestoreFolderId: String? = null
    private var pendingRestoreCategoryIds: List<String> = emptyList()

    // The note being typed before an edit opened the sheet; it comes back when the edit is over
    private var draftBeforeEdit: Pair<String, Color>? = null

    private val _waypointDeleted = kotlinx.coroutines.flow.MutableSharedFlow<DeletedWaypoint>(extraBufferCapacity = 4)
    /** Emits after a waypoint was deleted, so the screen can offer Undo. */
    val waypointDeleted = _waypointDeleted.asSharedFlow()

    // Completed once the stored session (if any) has been looked at, so a share that opened the app is judged correctly
    private val initialRestoreDone = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Waits until a session that was running when the app was killed is back. Whoever starts one from outside must wait for this. */
    suspend fun awaitReady() = initialRestoreDone.await()

    private val _notices = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Short messages for the person, such as why a tap did nothing ("A session is already running"). */
    val notices = _notices.asSharedFlow()

    private val _planStarted = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 4)
    /** Emits the day whose planned session was just started, so its plan can be taken off the Day page. */
    val planStarted = _planStarted.asSharedFlow()

    /** Says so, and answers true, when a session runs: what was asked for only works between two sessions. */
    private fun busyWithSession(): Boolean {
        val busy = _state.value.isRunning || _state.value.isPaused
        if (busy) _notices.tryEmit(ALREADY_RUNNING)
        return busy
    }

    /** Emits when a running focus block becomes full, so the screen can play its haptic. */
    private val _blockEnded = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val blockEnded = _blockEnded.asSharedFlow()
    /** The break is over (break coach): the screen buzzes. */
    private val _breakEnded = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val breakEnded = _breakEnded.asSharedFlow()

    private val _interruptionLogged = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Emits the id of an entry the Interrupted button just added, so the screen can offer a short Undo. */
    val interruptionLogged = _interruptionLogged.asSharedFlow()

    // The folder and tags of the last saved session are put on the chips once, when the app opens
    private var prefilledFromLastSession = false

    // The session currently shown as "your last timenote", so the label can follow its deletion.
    // lastSessionSeen guards against the short gap between saving and the list showing the new note.
    private var lastSessionId: String? = null
    private var lastSessionSeen = false

    // Clears the "voice memo unavailable" hint after a few seconds
    private var hintJob: Job? = null

    // Token of the last branch navigation that was applied (see SetParentLinks)
    private var lastBranchToken: String? = null

    // Token of the last "start in this folder" navigation that was applied (see PrepareInFolder)
    private var lastFolderToken: String? = null

    // Skips redundant notification updates (the loop ticks 4x/sec, the text changes 1x/sec)
    private var lastNotification: SessionNotification? = null
    /** Whether the notification may show the title on a locked screen (a Settings choice). */
    private var showOnLockScreen = false
    /** Break coach choices (Settings). */
    private var breakCoachOn = true
    private var breakSuggestionsOn = true
    /** The active time (millis) at which the stretch of work before the next break began: a break is sized by that stretch. */
    private var stretchStartActiveMillis = 0L

    // NATIVE JSON PARSER: Ignores unknown data and prevents crashes!
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    init {
        // 1. Listen for past Timenotes (To show "Last Session")
        viewModelScope.launch {
            sessionRepository.timenotes.collect { notes ->
                val chips = continueChips(notes)
                if (chips != _state.value.continueChips) _state.update { it.copy(continueChips = chips) }
                // a session brought back after the app was killed knows only the id of the one it branched from
                if (_state.value.parentTimenoteId != null && _state.value.parentSessionTitle == null) showOriginTitles()
                if (_state.value.isRunning || _state.value.isPaused) return@collect

                if (!prefilledFromLastSession && notes.isNotEmpty()) {
                    prefilledFromLastSession = true
                    prefillFromLastSession(notes.first())
                }

                if (lastSessionId != null && notes.any { it.id == lastSessionId }) lastSessionSeen = true
                // The session shown as "last timenote" was deleted (it had been in the list before)
                val shownSessionGone = lastSessionSeen && notes.none { it.id == lastSessionId }

                if (_state.value.timelineEvents.isEmpty() || shownSessionGone) {
                    val latest = notes.firstOrNull()
                    if (latest != null) {
                        lastSessionId = latest.id
                        lastSessionSeen = true
                        _state.update { it.copy(
                            displayTime = latest.duration,
                            lastSessionTitle = latest.title,
                            sessionTitle = "",
                            timelineEvents = latest.timelineEvents
                        )}
                    } else if (shownSessionGone) {
                        lastSessionId = null
                        lastSessionSeen = false
                        _state.update { it.copy(
                            displayTime = "00:00:00",
                            lastSessionTitle = "",
                            timelineEvents = emptyList()
                        )}
                    }
                }
            }
        }

        // 2. Load Tags
        viewModelScope.launch {
            sessionRepository.tags.collect { dbTags ->
                val restoredIds = pendingRestoreCategoryIds
                // ids stay pending until a tag with that id actually shows up
                pendingRestoreCategoryIds = restoredIds.filter { id -> dbTags.none { it.id == id } }
                _state.update { currentState ->
                    // Re-link selected categories to the fresh DB data (plus any ids awaiting restore)
                    val selectedIds = (currentState.selectedCategories.map { it.id } + restoredIds).distinct()
                    val updatedSelected = selectedIds.mapNotNull { id -> dbTags.find { it.id == id } }
                    currentState.copy(availableTags = dbTags, selectedCategories = updatedSelected)
                }
            }
        }

        // 3. Load Folders
        viewModelScope.launch {
            sessionRepository.folders.collect { dbFolders ->
                val restoredId = pendingRestoreFolderId
                // stays pending until a folder with that id actually shows up
                if (restoredId != null && dbFolders.any { it.id == restoredId }) pendingRestoreFolderId = null
                _state.update { currentState ->
                    val folderId = currentState.selectedFolder?.id ?: restoredId
                    val updatedSelectedFolder = dbFolders.find { it.id == folderId }
                    currentState.copy(availableFolders = dbFolders.forPicking(folderId), selectedFolder = updatedSelectedFolder)
                }
            }
        }

        // 4. RESTORE BACKUP (The Swipe-To-Kill Savior)
        viewModelScope.launch {
            settingsRepository.activeSessionBackupFlow.collect { jsonString ->
                if (!checkedLeftoverSilence) {
                    checkedLeftoverSilence = true
                    // no session running at app start, so Do Not Disturb must not still be on because of one (app killed)
                    if (jsonString == null) silencer?.restore()
                }
                if (jsonString != null && !hasRestoredBackup) {
                    hasRestoredBackup = true
                    try {
                        val backup = jsonParser.decodeFromString<ActiveSessionBackup>(jsonString)
                        applyBackup(backup)
                    } catch (e: Exception) {
                        // If anything goes wrong, safely clear the corrupted data without crashing!
                        com.oblutack.timenote.core.logError("TimerViewModel", "Discarding unreadable session backup", e)
                        settingsRepository.saveActiveSession(null)
                    }
                }
                initialRestoreDone.complete(Unit)
            }
        }

        viewModelScope.launch { settingsRepository.showSessionOnLockScreenFlow.collect { showOnLockScreen = it } }
        viewModelScope.launch { settingsRepository.breakCoachFlow.collect { breakCoachOn = it } }
        viewModelScope.launch { settingsRepository.breakSuggestionsFlow.collect { breakSuggestionsOn = it } }

        // 5. Listen for Android Notification Buttons
        viewModelScope.launch {
            serviceCommands.collect { command ->
                // A button of a widget or of the tile can be what woke the app: the running session has to be back first
                initialRestoreDone.await()
                when (command) {
                    TimerServiceCommand.PAUSE -> onAction(TimerAction.Pause)
                    TimerServiceCommand.RESUME -> onAction(TimerAction.Resume)
                    TimerServiceCommand.END -> onAction(TimerAction.EndFromNotification)
                    TimerServiceCommand.UNDO_END -> onAction(TimerAction.UndoEnd)
                    is TimerServiceCommand.AddNote -> addNoteFromNotification(command.text)
                }
            }
        }
    }

    /**
     * Makes the stored session the running one: the clock, title, notes, folder and tags. At app start it brings back a session
     * that was running when the app was killed; after Undo ([endedAtMillis] is when End was pressed) the time since then counts
     * as a break, or the pause simply goes on when the session had been paused.
     */
    private fun applyBackup(backup: ActiveSessionBackup, endedAtMillis: Long? = null) {
        clock.restore(
            startMillis = backup.startTimeMillis,
            totalPauseMillis = backup.totalPauseMillis,
            pauseStartMillis = backup.lastPauseStartTimeMillis,
            isPaused = backup.isPaused
        )

        // Resolve against what the repository already has; anything not loaded yet
        // is picked up by the tag/folder collectors above.
        val knownTags = sessionRepository.tags.value
        val knownFolders = sessionRepository.folders.value
        val restoredTags = backup.selectedCategoryIds.mapNotNull { id -> knownTags.find { it.id == id } }
        val restoredFolder = knownFolders.find { it.id == backup.selectedFolderId }
        pendingRestoreCategoryIds = backup.selectedCategoryIds.filter { id -> knownTags.none { it.id == id } }
        pendingRestoreFolderId = backup.selectedFolderId?.takeIf { restoredFolder == null }

        _state.update { it.copy(
            isRunning = true,
            isPaused = backup.isPaused,
            sessionTitle = backup.sessionTitle,
            timelineEvents = backup.timelineEvents,
            selectedCategories = restoredTags,
            selectedFolder = restoredFolder,
            parentTimenoteId = backup.parentTimenoteId,
            parentWaypointId = backup.parentWaypointId,
            continuesId = backup.continuesTimenoteId,
            carriedDescription = backup.description,
            intention = backup.intention,
            energy = backup.energy,
            targetMinutes = backup.targetMinutes,
            blockReached = backup.targetMinutes != null &&
                blockRemainingMillis(backup.targetMinutes, clock.activeMillis(now())) <= 0L
        )}

        timerServiceManager.startService()
        silenceNotifications()
        scheduleForgottenCheck()
        scheduleBlockEnd()
        // a restored session counts its whole work as one stretch (the breaks before are not known any more)
        stretchStartActiveMillis = 0L
        if (backup.isPaused) beginBreakCoach()
        startTicking()
        if (endedAtMillis != null) {
            if (!backup.isPaused) {
                clock.pause(endedAtMillis)
                val gap = clock.resume(now())
                addEventToTimeline("Resumed (Break was ${formatTime((gap / 1000).toInt())})", EventType.RESUME)
            }
            backupCurrentState()
        }
    }

    fun onAction(action: TimerAction) {
        when (action) {
            is TimerAction.Start -> whenReady { startTimer() }
            is TimerAction.Pause -> pauseTimer()
            is TimerAction.Resume -> resumeTimer()
            is TimerAction.End -> endTimer(forceSave = false)
            is TimerAction.EndFromNotification -> endFromNotification()
            is TimerAction.UndoEnd -> undoEnd()
            is TimerAction.UpdateSessionTitle -> {
                _state.update { it.copy(sessionTitle = action.text) }
                if (_state.value.isRunning) backupCurrentState()
            }

            is TimerAction.OpenAddNoteDialog -> {
                if (_state.value.isRunning) _state.update { it.copy(isAddNoteDialogOpen = true) }
            }
            is TimerAction.CloseAddNoteDialog -> if (_state.value.editingNoteId != null) finishEdit() else _state.update { it.copy(isAddNoteDialogOpen = false, dialogNoteText = "") }
            // Closed without choosing (swipe down, tap outside, Back): the draft stays for next time
            is TimerAction.DismissAddNoteDialog -> if (_state.value.editingNoteId != null) finishEdit() else _state.update { it.copy(isAddNoteDialogOpen = false) }
            is TimerAction.EditNote -> startEditingNote(action.id)
            is TimerAction.DeleteWaypoint -> deleteWaypoint(action.id)
            is TimerAction.LogInterruption -> logInterruption()
            is TimerAction.AskStillWorking -> askStillWorking()
            is TimerAction.ReceiveShared -> receiveShared(action.text)
            is TimerAction.StartWithShared -> startWithShared()
            is TimerAction.StartWithNote -> startWithText(action.text)
            is TimerAction.AddNoteText -> addNoteFromNotification(action.text)
            is TimerAction.DismissShared -> _state.update { it.copy(sharedStart = null) }
            is TimerAction.StillWorkingKeepGoing -> stillWorkingKeepGoing()
            is TimerAction.StillWorkingEndNow -> { _state.update { it.copy(stillWorking = null) }; endTimer(forceSave = false) }
            is TimerAction.StillWorkingEndAtLastActivity -> endAtLastActivity()
            is TimerAction.UndoInterruption -> deleteWaypoint(action.id, offerUndo = false)
            is TimerAction.RestoreWaypoint -> restoreWaypoint(action.deleted)
            is TimerAction.UpdateDialogNoteText -> _state.update { it.copy(dialogNoteText = action.text) }
            is TimerAction.UpdateDialogNoteColor -> _state.update { it.copy(dialogNoteColor = action.color) }
            is TimerAction.SaveNote -> saveNote()
            is TimerAction.SetFocusTarget -> setFocusTarget(action.minutes)
            is TimerAction.ApplyTemplate -> applyTemplate(action.template, action.planDay)
            is TimerAction.UpdateIntention -> { _state.update { it.copy(intention = action.text) }; backupCurrentState() }
            is TimerAction.SetEnergy -> { _state.update { it.copy(energy = if (it.energy == action.level) null else action.level.takeIf { l -> l in 1..MAX_ENERGY }) }; backupCurrentState() }
            is TimerAction.SetReviewOutcome -> _state.update { it.copy(reviewOutcome = if (it.reviewOutcome == action.outcome) null else action.outcome) }
            is TimerAction.SetReviewRating -> _state.update { it.copy(reviewRating = if (it.reviewRating == action.rating) null else action.rating) }
            is TimerAction.UpdateReviewReflection -> _state.update { it.copy(reviewReflection = action.text) }
            is TimerAction.Continue -> {
                // Navigation can deliver the same request again (tab re-entry): apply each one once, by its token
                if (action.token != null) {
                    if (action.token == lastBranchToken) return
                    lastBranchToken = action.token
                }
                continueSession(action.sessionId)
            }
            is TimerAction.StartContinuation -> whenReady { continueSession(action.sessionId); if (_state.value.continuesId == action.sessionId) startTimer() }
            is TimerAction.ClearContinuation -> _state.update { it.copy(continuesId = null, continuesTitle = null, carriedDescription = "") }
            is TimerAction.UpdateComposerText -> _state.update { it.copy(composerText = action.text) }
            is TimerAction.ToggleComposerLabel -> _state.update { it.copy(composerLabel = if (it.composerLabel == action.label) null else action.label) }
            is TimerAction.SendComposerNote -> sendComposerNote()

            is TimerAction.ToggleCategory -> {
                pendingRestoreCategoryIds = emptyList()
                _state.update { currentState ->
                    val currentList = currentState.selectedCategories
                    val newList = if (currentList.any { it.id == action.category.id }) {
                        currentList.filter { it.id != action.category.id }
                    } else {
                        currentList + action.category
                    }
                    currentState.copy(selectedCategories = newList)
                }
                if (_state.value.isRunning) backupCurrentState()
            }
            is TimerAction.SaveSession -> if (_state.value.summary != null) executeSave(_state.value.selectedCategories)
            is TimerAction.KeepGoing -> keepGoing()
            is TimerAction.DiscardSession -> discardSession()

            is TimerAction.OpenCreateTagDialog -> _state.update { it.copy(isCreateTagDialogOpen = true, tagBeingEditedId = null, newTagName = "", newTagDescription = "") }
            is TimerAction.CloseCreateTagDialog -> _state.update { it.copy(isCreateTagDialogOpen = false, newTagName = "", newTagDescription = "", tagBeingEditedId = null) }
            is TimerAction.UpdateNewTagName -> _state.update { it.copy(newTagName = action.name) }
            is TimerAction.UpdateNewTagDescription -> _state.update { it.copy(newTagDescription = action.description) }
            is TimerAction.UpdateNewTagColor -> _state.update { it.copy(newTagColor = action.color) }
            is TimerAction.SaveNewTag -> {
                val name = _state.value.newTagName
                if (name.isNotBlank()) {
                    val tagIdToSave = _state.value.tagBeingEditedId ?: newId()
                    val newTag = TimenoteFolder(
                        id = tagIdToSave,
                        name = name,
                        description = _state.value.newTagDescription,
                        sessionCount = 0,
                        color = _state.value.newTagColor
                    )
                    sessionRepository.saveTag(newTag)
                }
                _state.update { it.copy(isCreateTagDialogOpen = false, newTagName = "", newTagDescription = "", tagBeingEditedId = null) }
            }
            is TimerAction.ToggleTagMenu -> _state.update { it.copy(isTagMenuExpanded = !it.isTagMenuExpanded) }
            is TimerAction.ToggleTagsRowVisibility -> _state.update { it.copy(isTagsRowVisible = !it.isTagsRowVisible) }

            is TimerAction.SelectFolder -> {
                pendingRestoreFolderId = null
                val newSelection = if (_state.value.selectedFolder?.id == action.folder?.id) null else action.folder
                _state.update { it.copy(selectedFolder = newSelection) }
                if (_state.value.isRunning) backupCurrentState()
            }

            is TimerAction.PrepareInFolder -> {
                // The same navigation can deliver its arguments again (tab re-entry, rotation): apply each once
                if (action.token != null) {
                    if (action.token == lastFolderToken) return
                    lastFolderToken = action.token
                }
                if (busyWithSession()) return // a running session keeps its folder
                val folder = sessionRepository.folders.value.find { it.id == action.folderId }
                pendingRestoreFolderId = if (folder == null) action.folderId else null // picked up when folders load
                _state.update { it.copy(selectedFolder = folder) }
            }
            is TimerAction.OpenManageTagsSheet -> _state.update { it.copy(isManageTagsSheetOpen = true) }
            is TimerAction.CloseManageTagsSheet -> _state.update { it.copy(isManageTagsSheetOpen = false) }
            is TimerAction.DeleteTag -> sessionRepository.deleteTag(action.tagId)
            is TimerAction.EditTag -> {
                _state.update { it.copy(
                    isManageTagsSheetOpen = false,
                    isCreateTagDialogOpen = true,
                    tagBeingEditedId = action.tag.id,
                    newTagName = action.tag.name,
                    newTagDescription = action.tag.description ?: "",
                    newTagColor = action.tag.color
                ) }
            }
            is TimerAction.StartVoiceMemo -> {
                if (_state.value.isRunning) {
                    val fileName = "VoiceMemo_${newId()}"
                    val started = audioRecorder.startRecording(fileName)
                    _state.update { it.copy(
                        isRecordingVoiceMemo = started,
                        voiceMemoDuration = "00:00",
                        voiceMemoUnavailable = !started
                    ) }
                    hintJob?.cancel()
                    if (!started) {
                        hintJob = viewModelScope.launch {
                            delay(5_000L)
                            _state.update { it.copy(voiceMemoUnavailable = false) }
                        }
                    }
                }
            }
            is TimerAction.StopVoiceMemo -> stopVoiceMemo()
            is TimerAction.SetParentLinks -> {
                // The same navigation can deliver these arguments again (tab re-entry, rotation).
                // Apply each branch navigation once, identified by its token.
                if (action.token != null) {
                    if (action.token == lastBranchToken) return
                    lastBranchToken = action.token
                }
                if (action.parentId == null) {
                    _state.update { it.copy(parentTimenoteId = null, parentWaypointId = null, parentSessionTitle = null, parentWaypointTitle = null) }
                    return
                }
                // The session that runs has its own origin: it must not turn into a branch of this one
                if (busyWithSession()) return
                // a session starts from one origin
                _state.update { it.copy(
                    parentTimenoteId = action.parentId, parentWaypointId = action.waypointId,
                    continuesId = null, continuesTitle = null, carriedDescription = ""
                ) }
                viewModelScope.launch { showOriginTitles() }
            }
        }
    }

    /**
     * A new session starts with the folder and tags of the last one (the same work again is one tap on Start). Only when
     * nothing has been chosen yet, so a folder the person came from ("Start session" in a folder) is never replaced.
     */
    private fun prefillFromLastSession(last: Timenote) {
        val now = _state.value
        if (now.isRunning || now.isPaused || now.selectedCategories.isNotEmpty() || now.selectedFolder != null) return

        val knownTags = sessionRepository.tags.value
        val knownFolders = sessionRepository.folders.value
        val tagIds = last.tags.map { it.id }
        val tags = tagIds.mapNotNull { id -> knownTags.find { it.id == id } }
        val folder = knownFolders.find { it.id == last.folderId }
        // When the tag or folder lists have not loaded yet, the collectors above pick the ids up as they arrive
        if (knownTags.isEmpty()) pendingRestoreCategoryIds = tagIds
        if (folder == null && knownFolders.isEmpty()) pendingRestoreFolderId = last.folderId
        _state.update { it.copy(selectedCategories = tags, selectedFolder = folder) }
    }

    /** Looks up the names of the session this one branches from or continues, for the line above the clock. */
    private fun showOriginTitles() {
        val current = _state.value
        val parent = current.parentTimenoteId?.let { sessionRepository.getTimenoteById(it) }
        val earlier = current.continuesId?.let { sessionRepository.getTimenoteById(it) }
        if (parent == null && earlier == null) return
        _state.update { it.copy(
            parentSessionTitle = parent?.title?.ifBlank { "Untitled session" } ?: it.parentSessionTitle,
            parentWaypointTitle = parent?.timelineEvents?.find { e -> e.id == current.parentWaypointId }?.title ?: it.parentWaypointTitle,
            continuesTitle = earlier?.title ?: it.continuesTitle
        ) }
    }

    /**
     * Runs [block] now, or as soon as the stored session has been looked at. In the first moment after the app opens a session that
     * was running is not back yet, and starting a new one then would overwrite it.
     */
    private fun whenReady(block: () -> Unit) {
        if (initialRestoreDone.isCompleted) block() else viewModelScope.launch { initialRestoreDone.await(); block() }
    }

    private fun startTimer() {
        if (undoableEnd != null) { undoableEnd = null; timerServiceManager.cancelEndUndo() }
        if (_state.value.isRunning) return
        // Started from outside (a widget, the tile) while the last session still waits in its summary: save that one first
        if (_state.value.summary != null) executeSave(_state.value.selectedCategories)
        _state.value.planDay?.let { _planStarted.tryEmit(it) }

        if (_state.value.timelineEvents.isNotEmpty()) {
            _state.update {
                TimerState(
                    sessionTitle = it.sessionTitle,
                    selectedCategories = it.selectedCategories,
                    availableTags = it.availableTags,
                    availableFolders = it.availableFolders,
                    selectedFolder = it.selectedFolder,
                    parentTimenoteId = it.parentTimenoteId,
                    parentWaypointId = it.parentWaypointId,
                    parentSessionTitle = it.parentSessionTitle,
                    parentWaypointTitle = it.parentWaypointTitle,
                    continuesId = it.continuesId,
                    continuesTitle = it.continuesTitle,
                    carriedDescription = it.carriedDescription,
                    intention = it.intention,
                    energy = it.energy,
                    targetMinutes = it.targetMinutes,
                    continueChips = it.continueChips
                )
            }
        }

        clock.start(now())
        hasRestoredBackup = true
        scheduleForgottenCheck()
        _state.update { it.copy(planDay = null, blockReached = false, activeSeconds = 0, breakTargetMinutes = null, breakReached = false, breakSuggestion = null) }
        stretchStartActiveMillis = 0L

        addEventToTimeline("Session Started", EventType.START)

        if (_state.value.parentSessionTitle != null && _state.value.parentWaypointTitle != null) {
            val branchMessage = "Branched from: ${_state.value.parentWaypointTitle} (${_state.value.parentSessionTitle})"
            addEventToTimeline(branchMessage, EventType.NOTE, Palette.Purple) // Purple to signify a branch!
        }

        _state.update { it.copy(isRunning = true, isPaused = false) }
        scheduleBlockEnd()

        timerServiceManager.startService()
        silenceNotifications()
        backupCurrentState()
        startTicking()
    }

    private fun pauseTimer() {
        if (!_state.value.isRunning || _state.value.isPaused) return

        clock.pause(now())
        timerServiceManager.cancelBlockEnd()
        addEventToTimeline("Paused", EventType.PAUSE)

        _state.update { it.copy(isPaused = true) }
        beginBreakCoach()
        backupCurrentState()
    }

    /** Break coach: sizes the break by the work before it, and asks for the notification at its end. */
    private fun beginBreakCoach() {
        if (!breakCoachOn) return
        val now = now()
        val worked = clock.activeMillis(now) - stretchStartActiveMillis
        val target = breakTargetMinutes(worked)
        val breakNumber = _state.value.timelineEvents.count { it.type == EventType.PAUSE }.coerceAtLeast(1)
        val over = breakIsOver(target, clock.currentPauseMillis(now) / 1000)
        _state.update {
            it.copy(
                breakTargetMinutes = target,
                breakReached = over,
                breakSuggestion = if (breakSuggestionsOn) breakSuggestion(breakNumber) else null
            )
        }
        if (!over) {
            val remaining = breakRemainingMillis(target, clock.currentPauseMillis(now))
            timerServiceManager.scheduleBreakEnd(remaining, _state.value.sessionTitle.ifBlank { "Break" }, target)
        }
    }

    /** Break coach, on every tick of a break: once, when the break is over, the screen buzzes and the notification shows. */
    private fun checkBreakReached(now: Long) {
        val target = _state.value.breakTargetMinutes ?: return
        if (_state.value.breakReached) return
        if (!breakIsOver(target, clock.currentPauseMillis(now) / 1000)) return
        _state.update { it.copy(breakReached = true) }
        _breakEnded.tryEmit(Unit)
        timerServiceManager.announceBreakEnd(_state.value.sessionTitle.ifBlank { "Break" }, target)
    }

    private fun endBreakCoach() {
        timerServiceManager.cancelBreakEnd()
        _state.update { it.copy(breakTargetMinutes = null, breakReached = false, breakSuggestion = null) }
    }

    private fun resumeTimer() {
        if (!_state.value.isPaused) return

        val pauseDurationMillis = clock.resume(now())

        val pauseDurationStr = formatTime((pauseDurationMillis / 1000).toInt())
        addEventToTimeline("Resumed (Break was $pauseDurationStr)", EventType.RESUME)

        _state.update { it.copy(isPaused = false) }
        endBreakCoach()
        stretchStartActiveMillis = clock.activeMillis(now())
        scheduleBlockEnd()
        backupCurrentState()
    }

    /** [atMillis] ends the session at an earlier moment ("End at last activity"); the time after it is not counted. */
    private fun endTimer(forceSave: Boolean = false, atMillis: Long? = null) {
        if (!_state.value.isRunning && !_state.value.isPaused) return

        // What is still being recorded or typed belongs to this session: it is kept, not lost
        if (_state.value.isRecordingVoiceMemo) stopVoiceMemo(atMillis)
        if (_state.value.composerText.isNotBlank()) sendComposerNote(atMillis)

        timerJob?.cancel()
        timerServiceManager.stopService()
        timerServiceManager.cancelForgottenCheck()
        timerServiceManager.cancelBlockEnd()
        timerServiceManager.cancelBreakEnd()
        restoreNotifications()

        // Freeze the math right now, BEFORE we change the state
        val now = atMillis ?: now()
        frozenActiveSeconds = clock.activeSeconds(now)
        frozenPauseSeconds = clock.pauseSeconds(now)
        // -----------------------------------------------------------------------

        endedAtMillis = now

        // 1. SET TO FALSE IMMEDIATELY so backups are blocked!
        _state.update { it.copy(isRunning = false, isPaused = false) }

        // 2. Add the timeline event (Now it won't back up)
        val title = _state.value.sessionTitle.ifBlank { "Untitled session" }
        addEventToTimeline("Session Ended: $title", EventType.END, atMillis = atMillis)

        // The backup of the running session stays until the session is saved or discarded: if the app is killed while
        // the summary is open, the session comes back instead of being lost.
        if (forceSave) {
            executeSave(_state.value.selectedCategories)
        } else {
            _state.update { it.copy(summary = SessionSummary(frozenActiveSeconds, frozenPauseSeconds, noteCount(it.timelineEvents))) }
        }
    }

    /**
     * End from the notification asks nothing and saves at once. For a few seconds the notification offers Undo, which deletes
     * that saved session again and carries on with the running one (see [undoEnd]).
     */
    private fun endFromNotification() {
        if (!_state.value.isRunning && !_state.value.isPaused) return
        val json = currentBackupJson()
        val endedAt = now()
        endTimer(forceSave = true)
        val id = lastSessionId ?: return
        undoableEnd = UndoableEnd(json, id, endedAt)
        timerServiceManager.offerEndUndo(_state.value.lastSessionTitle, formatTime(frozenActiveSeconds))
    }

    /** Takes back an End from the notification, if it was only a moment ago and nothing new has started since. */
    private fun undoEnd() {
        val undo = undoableEnd ?: return
        undoableEnd = null
        timerServiceManager.cancelEndUndo()
        val current = _state.value
        if (current.isRunning || current.isPaused || current.summary != null) return
        if (now() - undo.endedAtMillis > UNDO_END_MILLIS) return
        val backup = try {
            jsonParser.decodeFromString<ActiveSessionBackup>(undo.backupJson)
        } catch (e: Exception) {
            com.oblutack.timenote.core.logError("TimerViewModel", "Could not read the session to bring back", e)
            return
        }
        sessionRepository.hardDeleteTimenote(undo.savedId)
        applyBackup(backup, undo.endedAtMillis)
    }

    private fun noteCount(events: List<TimelineEvent>): Int =
        events.count { it.type == EventType.NOTE && !it.title.startsWith("Branched from:") }

    /**
     * Takes the end back. The time between End and now counts as a break (the session was not worked on), unless the
     * session was paused when it ended: then the pause simply goes on.
     */
    private fun keepGoing() {
        if (_state.value.summary == null) return
        val current = now()
        val wasPaused = clock.isPaused
        val timeline = _state.value.timelineEvents.let { events -> if (events.firstOrNull()?.type == EventType.END) events.drop(1) else events }
        _state.update { it.copy(timelineEvents = timeline, summary = null, isRunning = true, isPaused = wasPaused) }

        if (!wasPaused) {
            clock.pause(endedAtMillis)
            val gap = clock.resume(current)
            addEventToTimeline("Resumed (Break was ${formatTime((gap / 1000).toInt())})", EventType.RESUME)
        }
        timerServiceManager.startService()
        silenceNotifications()
        scheduleForgottenCheck()
        scheduleBlockEnd()
        if (wasPaused) beginBreakCoach()
        backupCurrentState()
        startTicking()
    }

    /** Do Not Disturb on for the session (only when the person chose that and allowed it). */
    private fun silenceNotifications() {
        val silencer = silencer ?: return
        viewModelScope.launch { silencer.silence() }
    }

    /** The session ended: Do Not Disturb back to how it was. */
    private fun restoreNotifications() {
        val silencer = silencer ?: return
        viewModelScope.launch { silencer.restore() }
    }

    /** Throws the ended session away: nothing is saved, the backup is removed, the chips stay for the next one. */
    private fun discardSession() {
        if (_state.value.summary == null) return
        viewModelScope.launch { settingsRepository.saveActiveSession(null) }
        val latest = sessionRepository.timenotes.value.firstOrNull()
        _state.update { it.copy(
            summary = null,
            sessionTitle = "",
            displayTime = latest?.duration ?: "00:00:00",
            lastSessionTitle = latest?.title ?: "",
            timelineEvents = latest?.timelineEvents ?: emptyList(),
            parentTimenoteId = null,
            parentWaypointId = null,
            parentSessionTitle = null,
            parentWaypointTitle = null,
            continuesId = null,
            continuesTitle = null,
            carriedDescription = "",
            intention = "",
            energy = null,
            targetMinutes = null,
            blockReached = false,
            reviewOutcome = null,
            reviewRating = null,
            reviewReflection = ""
        ) }
    }

    private fun executeSave(categories: List<TimenoteFolder>) {
        val title = _state.value.sessionTitle.ifBlank { "Untitled session" }

        // Saved: the running-session backup is no longer needed
        viewModelScope.launch { settingsRepository.saveActiveSession(null) }

        // The title may have been changed in the summary
        val events = _state.value.timelineEvents.map { e ->
            if (e.type == EventType.END) e.copy(title = "Session Ended: $title") else e
        }

        val intention = _state.value.intention.orNullIfBlank()
        val timestampId = newId()
        lastSessionId = timestampId
        lastSessionSeen = false

        val newTimenote = Timenote(
            id = timestampId,
            folderId = _state.value.selectedFolder?.id,
            title = title,
            description = _state.value.carriedDescription,
            // Just use the math we already froze
            duration = formatTime(frozenActiveSeconds + frozenPauseSeconds),
            activeSeconds = frozenActiveSeconds,
            pauseSeconds = frozenPauseSeconds,
            // when End was pressed, not when the summary was closed: the summary may stay open for a while
            createdAt = endedAtMillis,
            // ----------------------------------------------------
            tags = categories,
            timelineEvents = events,
            parentTimenoteId = _state.value.parentTimenoteId,
            parentWaypointId = _state.value.parentWaypointId,
            continuesId = _state.value.continuesId,
            intention = intention,
            intentionOutcome = _state.value.reviewOutcome.takeIf { intention != null },
            rating = _state.value.reviewRating?.takeIf { it in 1..MAX_RATING },
            reflection = _state.value.reviewReflection.orNullIfBlank(),
            energy = _state.value.energy?.takeIf { it in 1..MAX_ENERGY }
        )

        sessionRepository.saveTimenote(newTimenote)

        _state.update { it.copy(
            summary = null,
            timelineEvents = events,
            selectedCategories = categories,
            lastSessionTitle = title,
            sessionTitle = "",
            // The branch is finished; clear the display titles too, or the banner stays up and the
            // next unrelated session would get a bogus "Branched from" waypoint.
            parentTimenoteId = null,
            parentWaypointId = null,
            parentSessionTitle = null,
            parentWaypointTitle = null,
            continuesId = null,
            continuesTitle = null,
            carriedDescription = "",
            intention = "",
            energy = null,
            targetMinutes = null,
            blockReached = false,
            reviewOutcome = null,
            reviewRating = null,
            reviewReflection = ""
        ) }
    }

    /**
     * Gets the idle timer ready to continue [sessionId]: its title, folder and tags, and the open items of its checklist as the
     * starting description. A branch that was waiting is dropped (a session starts from one origin). Only while idle.
     */
    private fun continueSession(sessionId: String) {
        if (busyWithSession()) return
        if (_state.value.summary != null) executeSave(_state.value.selectedCategories)
        val old = sessionRepository.getTimenoteById(sessionId)?.takeIf { !it.isDeleted && it.deletedAt == null } ?: return
        val knownTags = sessionRepository.tags.value
        _state.update { it.copy(
            sessionTitle = old.title,
            selectedFolder = old.folderId?.let { id -> sessionRepository.folders.value.find { f -> f.id == id } },
            selectedCategories = old.tags.mapNotNull { t -> knownTags.find { it.id == t.id } },
            planDay = null,
            continuesId = old.id,
            continuesTitle = old.title,
            carriedDescription = uncheckedItems(old.description),
            parentTimenoteId = null,
            parentWaypointId = null,
            parentSessionTitle = null,
            parentWaypointTitle = null
        ) }
    }

    /** Opens the note sheet on an existing note; what was being typed is kept for afterwards. */
    private fun startEditingNote(id: String) {
        val current = _state.value
        if (!current.isRunning || current.editingNoteId != null) return
        val event = current.timelineEvents.find { it.id == id } ?: return
        if (!event.canEditWhileRunning()) return
        draftBeforeEdit = current.dialogNoteText to current.dialogNoteColor
        _state.update { it.copy(
            editingNoteId = id,
            dialogNoteText = event.title.removePrefix("Note: "),
            dialogNoteColor = event.color ?: Palette.Blue,
            isAddNoteDialogOpen = true
        ) }
    }

    /** Closes the note sheet after an edit (saved or not) and brings back the note that was being typed. */
    private fun finishEdit() {
        val draft = draftBeforeEdit
        draftBeforeEdit = null
        _state.update { it.copy(
            editingNoteId = null,
            isAddNoteDialogOpen = false,
            dialogNoteText = draft?.first ?: "",
            dialogNoteColor = draft?.second ?: Palette.Blue
        ) }
    }

    /**
     * Text or a link another app shared into Timenote. While a session runs, the note sheet opens with it filled in (so
     * a comment can be added before saving). Otherwise the person is asked whether to start a session with it as its first note.
     */
    private fun receiveShared(text: String) {
        viewModelScope.launch {
            initialRestoreDone.await()
            // an ended session is waiting to be saved or discarded: the share waits for that, then is handled as usual
            if (_state.value.summary != null) _state.first { it.summary == null }
            val current = _state.value
            when {
                current.isRunning -> {
                    if (current.editingNoteId != null) finishEdit()
                    _state.update { cur ->
                        cur.copy(
                            isAddNoteDialogOpen = true,
                            dialogNoteText = if (cur.dialogNoteText.isBlank()) text else cur.dialogNoteText + "\n" + text
                        )
                    }
                }
                else -> _state.update { it.copy(sharedStart = text) }
            }
        }
    }

    private fun startWithShared() {
        val text = _state.value.sharedStart ?: return
        _state.update { it.copy(sharedStart = null) }
        startWithText(text)
    }

    private fun startWithText(text: String) {
        if (_state.value.isRunning || _state.value.isPaused || _state.value.summary != null) return
        startTimer()
        if (_state.value.isRunning) {
            addEventToTimeline("Note: $text", EventType.NOTE, Palette.Blue)
            backupCurrentState()
        }
    }

    /** The time to wait before asking "still working?": the threshold for this person, minus what has already passed. */
    private fun scheduleForgottenCheck(repeatAfterMillis: Long? = null) {
        val delay = repeatAfterMillis ?: run {
            val recent = sessionRepository.timenotes.value.sortedByDescending { it.createdAt }
                .take(com.oblutack.timenote.core.FORGOTTEN_HISTORY_SIZE).map { it.activeSeconds + it.pauseSeconds }
            val threshold = com.oblutack.timenote.core.forgottenTimerThresholdMillis(recent)
            (threshold - clock.elapsedSeconds(now()) * 1000L).coerceAtLeast(60_000L)
        }
        timerServiceManager.scheduleForgottenCheck(delay)
    }

    /** The moment of the newest entry of the timeline (start, note, pause, ...): the last sign that the person was there. */
    private fun lastActivityMillis(): Long {
        val newest = _state.value.timelineEvents.firstOrNull() ?: return clock.startMillis
        val seconds = com.oblutack.timenote.core.parseDurationSeconds(newest.timestamp) ?: return now()
        return clock.startMillis + seconds * 1000L
    }

    private fun askStillWorking() {
        val current = _state.value
        if (!current.isRunning || current.summary != null) return
        val t = now()
        val sinceLast = ((t - lastActivityMillis()) / 1000).toInt().coerceAtLeast(0)
        _state.update { it.copy(stillWorking = StillWorkingPrompt(clock.elapsedSeconds(t), sinceLast)) }
    }

    private fun stillWorkingKeepGoing() {
        _state.update { it.copy(stillWorking = null) }
        scheduleForgottenCheck(repeatAfterMillis = com.oblutack.timenote.core.FORGOTTEN_REPEAT_MILLIS)
    }

    /** Ends the session as of its last activity, so the forgotten time is not counted; the summary still opens. */
    private fun endAtLastActivity() {
        val at = lastActivityMillis()
        _state.update { it.copy(stillWorking = null) }
        endTimer(forceSave = false, atMillis = if (at < now()) at else null)
    }

    /**
     * "Interrupted" is an ordinary note with a fixed colour, so older versions of the app (on a second phone) show it as a
     * note and the stored format does not change. Nothing is paused: the clock keeps running.
     */
    private fun logInterruption() {
        if (!_state.value.isRunning) return
        val id = addEventToTimeline("Note: Interrupted", EventType.NOTE, Palette.Coral)
        _interruptionLogged.tryEmit(id)
    }

    private fun deleteWaypoint(id: String, offerUndo: Boolean = true) {
        val current = _state.value
        if (!current.isRunning) return
        val index = current.timelineEvents.indexOfFirst { it.id == id }
        if (index < 0) return
        val event = current.timelineEvents[index]
        if (!event.canDeleteWhileRunning()) return
        val deleted = DeletedWaypoint(event, olderCount = current.timelineEvents.size - index - 1)
        _state.update { it.copy(timelineEvents = reflag(it.timelineEvents.filterNot { e -> e.id == id })) }
        backupCurrentState()
        if (offerUndo) _waypointDeleted.tryEmit(deleted)
    }

    /** Puts a deleted waypoint back where it was, even when newer entries were added since. */
    private fun restoreWaypoint(deleted: DeletedWaypoint) {
        if (!_state.value.isRunning) return
        if (_state.value.timelineEvents.any { it.id == deleted.event.id }) return
        _state.update { current ->
            val position = (current.timelineEvents.size - deleted.olderCount).coerceIn(0, current.timelineEvents.size)
            val events = current.timelineEvents.toMutableList().apply { add(position, deleted.event) }
            current.copy(timelineEvents = reflag(events))
        }
        backupCurrentState()
    }

    private fun reflag(events: List<TimelineEvent>): List<TimelineEvent> =
        events.mapIndexed { index, event -> event.copy(isLastItem = index == events.lastIndex) }

    /** Stops the recording and puts the memo on the timeline ([atMillis]: at an earlier moment, for a session ended in the past). */
    private fun stopVoiceMemo(atMillis: Long? = null) {
        val savedPath = audioRecorder.stopRecording()
        _state.update { it.copy(isRecordingVoiceMemo = false) }
        if (savedPath != null && _state.value.isRunning) {
            addEventToTimeline("Voice Memo attached", EventType.NOTE, null, audioFiles.toRef(savedPath), atMillis = atMillis)
        }
    }

    /** Adds what is typed in the note bar as a note; a chosen label gives it the label's colour. The label resets, the bar stays ready. */
    private fun sendComposerNote(atMillis: Long? = null) {
        val current = _state.value
        val text = current.composerText.trim()
        if (text.isEmpty() || !current.isRunning) return
        val label = current.composerLabel
        addEventToTimeline("Note: $text", EventType.NOTE, label?.let { noteLabelColor(it) } ?: Palette.Blue, atMillis = atMillis, label = label)
        _state.update { it.copy(composerText = "", composerLabel = null) }
        backupCurrentState()
    }

    /** A note typed into the notification's reply field: a plain note, added to the running session. */
    private fun addNoteFromNotification(text: String) {
        val note = text.trim()
        if (note.isEmpty() || !_state.value.isRunning) return
        addEventToTimeline("Note: $note", EventType.NOTE, Palette.Blue)
        backupCurrentState()
    }

    private fun saveNote() {
        val noteText = _state.value.dialogNoteText
        if (noteText.isBlank() || !_state.value.isRunning) return

        val editingId = _state.value.editingNoteId
        if (editingId != null) {
            val color = _state.value.dialogNoteColor
            _state.update { s -> s.copy(timelineEvents = s.timelineEvents.map { e ->
                if (e.id == editingId) e.copy(title = "Note: $noteText", color = color) else e
            }) }
            finishEdit()
            backupCurrentState()
            return
        }

        addEventToTimeline("Note: $noteText", EventType.NOTE, _state.value.dialogNoteColor)

        _state.update { it.copy(
            isAddNoteDialogOpen = false,
            dialogNoteText = "",
            dialogNoteColor = Palette.Blue
        ) }
        backupCurrentState()
    }

    /** Fills in the idle timer from a template or a planned session. */
    private fun applyTemplate(t: SessionTemplate, planDay: Int?) {
        val current = _state.value
        if (current.isRunning || current.isPaused || current.summary != null) return
        val knownTags = sessionRepository.tags.value
        _state.update { it.copy(
            sessionTitle = t.title,
            selectedFolder = t.folderId?.let { id -> sessionRepository.folders.value.find { f -> f.id == id } },
            selectedCategories = t.tagIds.mapNotNull { id -> knownTags.find { it.id == id } },
            targetMinutes = cleanFocusBlockMinutes(t.focusMinutes),
            blockReached = false,
            continuesId = null,
            continuesTitle = null,
            carriedDescription = t.checklist,
            planDay = planDay
        ) }
    }

    /** Chooses (or clears) the focus block. A running block is measured from the time worked so far. */
    private fun setFocusTarget(minutes: Int?) {
        val clean = cleanFocusBlockMinutes(minutes)
        val next = if (clean == _state.value.targetMinutes) null else clean
        _state.update { it.copy(targetMinutes = next, blockReached = false) }
        timerServiceManager.cancelBlockEnd()
        if (_state.value.isRunning && !_state.value.isPaused) {
            if (next != null && blockRemainingMillis(next, clock.activeMillis(now())) <= 0L) _state.update { it.copy(blockReached = true) }
            else scheduleBlockEnd()
        }
        backupCurrentState()
    }

    /** Asks for the chime at the moment the block will be full (only while time is being worked). */
    private fun scheduleBlockEnd() {
        val target = _state.value.targetMinutes ?: return
        if (_state.value.blockReached || !_state.value.isRunning || clock.isPaused) return
        val remaining = blockRemainingMillis(target, clock.activeMillis(now()))
        if (remaining <= 0L) return
        timerServiceManager.scheduleBlockEnd(remaining, _state.value.sessionTitle.ifBlank { "Focus block" }, target)
    }

    /** Once per block: the time worked has reached the target, so the screen buzzes and the notification chimes. */
    private fun checkBlockReached(now: Long) {
        val target = _state.value.targetMinutes ?: return
        if (_state.value.blockReached) return
        if (blockRemainingMillis(target, clock.activeMillis(now)) > 0L) return
        _state.update { it.copy(blockReached = true) }
        _blockEnded.tryEmit(Unit)
        timerServiceManager.announceBlockEnd(_state.value.sessionTitle.ifBlank { "Focus block" }, target)
    }

    /** Posts the session notification again only when something besides its ticking clock changed (a note, a pause, block progress). */
    private fun postNotification(isPaused: Boolean, clockBaseMillis: Long) {
        val s = _state.value
        val notification = buildSessionNotification(
            title = s.sessionTitle,
            folderName = s.selectedFolder?.name,
            folderArgb = s.selectedFolder?.color?.toArgb(),
            noteCount = s.timelineEvents.count { it.type == EventType.NOTE },
            isPaused = isPaused,
            clockBaseMillis = clockBaseMillis,
            targetMinutes = s.targetMinutes,
            blockReached = s.blockReached,
            activeSeconds = s.activeSeconds,
            showOnLockScreen = showOnLockScreen,
            strip = if (timerServiceManager.supportsLiveUpdate) buildSessionStrip(s.timelineEvents, s.elapsedSeconds + s.pauseSeconds) else null,
        )
        val comparable = notification.withoutClock()
        if (comparable == lastNotification) return
        lastNotification = comparable
        timerServiceManager.updateNotification(notification)
    }

    private fun startTicking() {
        timerJob?.cancel()
        lastNotification = null
        timerJob = viewModelScope.launch {
            while (true) {
                delay(250L)

                val now = now()

                if (_state.value.isPaused) {
                    // 1. The Pause Timer (Ticking)
                    val formattedPause = formatTime((clock.currentPauseMillis(now) / 1000).toInt())

                    // 2. The Main Timer (FROZEN)
                    // We freeze it at the exact moment you hit the Pause button
                    val formattedFrozenTotal = formatTime((clock.displayElapsedMillis(now) / 1000).toInt())

                    _state.update { it.copy(
                        currentPauseTime = formattedPause,
                        displayTime = formattedFrozenTotal,
                        elapsedSeconds = clock.displayElapsedMillis(now) / 1000,
                        activeSeconds = clock.activeMillis(now) / 1000,
                        pauseSeconds = clock.currentPauseMillis(now) / 1000
                    ) }

                    checkBreakReached(now)
                    postNotification(isPaused = true, clockBaseMillis = now - clock.currentPauseMillis(now))
                } else {
                    // 1. The Main Timer (Ticking Total Time)
                    val totalElapsedMillis = clock.displayElapsedMillis(now)
                    val formattedTotal = formatTime((totalElapsedMillis / 1000).toInt())

                    _state.update { it.copy(displayTime = formattedTotal, elapsedSeconds = totalElapsedMillis / 1000, pauseSeconds = 0, activeSeconds = clock.activeMillis(now) / 1000) }
                    checkBlockReached(now)

                    // NATIVE MATH: the phone counts the clock itself from this moment
                    postNotification(isPaused = false, clockBaseMillis = now - totalElapsedMillis)
                }
            }
        }
    }

    private fun addEventToTimeline(title: String, type: EventType, color: Color? = null, audioPath: String? = null, atMillis: Long? = null, label: NoteLabel? = null): String {
        val now = atMillis ?: now()
        val totalElapsedSeconds = clock.elapsedSeconds(now)

        val newEvent = TimelineEvent(
            id = newId(),
            title = title,
            timestamp = formatTime(totalElapsedSeconds),
            type = type,
            isLastItem = false,
            color = color,
            audioPath = audioPath,
            label = label
        )

        _state.update { currentState ->
            val updatedList = listOf(newEvent) + currentState.timelineEvents
            val finalizedList = updatedList.mapIndexed { index, event ->
                event.copy(isLastItem = index == updatedList.lastIndex)
            }
            currentState.copy(timelineEvents = finalizedList)
        }

        backupCurrentState()
        return newEvent.id
    }

    private fun backupCurrentState() {

        if (!_state.value.isRunning && !_state.value.isPaused) return

        val json = currentBackupJson()
        viewModelScope.launch { settingsRepository.saveActiveSession(json) }
    }

    private fun currentBackupJson(): String {
        val backup = ActiveSessionBackup(
            sessionTitle = _state.value.sessionTitle,
            startTimeMillis = clock.startMillis,
            totalPauseMillis = clock.totalPauseMillis,
            lastPauseStartTimeMillis = if (clock.isPaused) clock.pauseStartMillis else null,
            isPaused = _state.value.isPaused,
            timelineEvents = _state.value.timelineEvents,
            selectedFolderId = _state.value.selectedFolder?.id,
            selectedCategoryIds = _state.value.selectedCategories.map { it.id },
            parentTimenoteId = _state.value.parentTimenoteId,
            parentWaypointId = _state.value.parentWaypointId,
            continuesTimenoteId = _state.value.continuesId,
            description = _state.value.carriedDescription,
            intention = _state.value.intention,
            targetMinutes = _state.value.targetMinutes,
            energy = _state.value.energy
        )
        return jsonParser.encodeToString(backup)
    }

    private fun formatTime(totalSeconds: Int): String = com.oblutack.timenote.core.formatDuration(totalSeconds)

}

sealed class TimerAction {
    data object Start : TimerAction()
    data object Pause : TimerAction()
    data object Resume : TimerAction()
    data object End : TimerAction()
    data object EndFromNotification : TimerAction()
    /** Takes back the End from the notification (its Undo button). */
    data object UndoEnd : TimerAction()
    data class UpdateSessionTitle(val text: String) : TimerAction()
    data object OpenAddNoteDialog : TimerAction()
    /** Starts a session with [text] as its first note (an Inbox note used). */
    data class StartWithNote(val text: String) : TimerAction()
    /** Adds [text] to the running session as a note at this moment (an Inbox note used). */
    data class AddNoteText(val text: String) : TimerAction()
    data object CloseAddNoteDialog : TimerAction()
    data object DismissAddNoteDialog : TimerAction()
    data class UpdateDialogNoteText(val text: String) : TimerAction()
    data class UpdateDialogNoteColor(val color: Color) : TimerAction()
    data object SaveNote : TimerAction()
    /** Picks the focus block length (minutes) before or during a session; picking the chosen one again, or null, clears it. */
    data class SetFocusTarget(val minutes: Int?) : TimerAction()
    /** Fills the idle timer from a template (title, folder, tags, focus block, checklist), or from the plan of [planDay]. Does not start the session. */
    data class ApplyTemplate(val template: SessionTemplate, val planDay: Int? = null) : TimerAction()
    data class UpdateIntention(val text: String) : TimerAction()
    /** Picks the 1 to 5 energy level before the session; tapping the chosen one again clears it. */
    data class SetEnergy(val level: Int) : TimerAction()
    /** Picks the answer to "Did you?"; picking the chosen one again clears it. */
    data class SetReviewOutcome(val outcome: IntentionOutcome) : TimerAction()
    /** Picks the 1 to 5 rating; tapping the chosen one again clears it. */
    data class SetReviewRating(val rating: Int) : TimerAction()
    data class UpdateReviewReflection(val text: String) : TimerAction()
    /** Prepares a new session that continues [sessionId]: its title, folder and tags, and its open checklist items. Does not start it. */
    data class Continue(val sessionId: String, val token: String? = null) : TimerAction()
    /** As [Continue], and starts the session. */
    data class StartContinuation(val sessionId: String) : TimerAction()
    data object ClearContinuation : TimerAction()
    data class UpdateComposerText(val text: String) : TimerAction()
    /** Picks the label for the note being typed; picking the chosen one again takes it off. */
    data class ToggleComposerLabel(val label: NoteLabel) : TimerAction()
    data object SendComposerNote : TimerAction()
    data class ToggleCategory(val category: TimenoteFolder) : TimerAction()
    /** Saves the ended session with the chosen folder and tags (also what closing the summary does: nothing is ever lost). */
    data object SaveSession : TimerAction()
    /** From the summary: take the end back and carry on. */
    data object KeepGoing : TimerAction()
    /** From the summary: throw the session away (the screen asks first). */
    data object DiscardSession : TimerAction()
    data object OpenCreateTagDialog : TimerAction()
    data object CloseCreateTagDialog : TimerAction()
    data class UpdateNewTagName(val name: String) : TimerAction()
    data class UpdateNewTagDescription(val description: String) : TimerAction()
    data class UpdateNewTagColor(val color: Color) : TimerAction()
    data object SaveNewTag : TimerAction()
    data object ToggleTagMenu : TimerAction()
    data object ToggleTagsRowVisibility : TimerAction()
    data class SelectFolder(val folder: ProjectFolder?) : TimerAction()
    /** Opens the timer ready to record into this folder (from the folder's "Start Session" button). */
    data class PrepareInFolder(val folderId: String, val token: String? = null) : TimerAction()
    data object OpenManageTagsSheet : TimerAction()
    data object CloseManageTagsSheet : TimerAction()
    data class DeleteTag(val tagId: String) : TimerAction()
    data class EditTag(val tag: TimenoteFolder) : TimerAction()
    data class SetParentLinks(val parentId: String?, val waypointId: String?, val token: String? = null) : TimerAction()
    data object StartVoiceMemo : TimerAction()
    data object StopVoiceMemo : TimerAction()
    /** Long-press menu on a note of the running session. */
    data class EditNote(val id: String) : TimerAction()
    data class DeleteWaypoint(val id: String) : TimerAction()
    /** The Interrupted button: a note at this moment, without pausing. */
    data object LogInterruption : TimerAction()
    /** The reminder notification was tapped. */
    data object AskStillWorking : TimerAction()
    /** Another app shared this text or link into Timenote. */
    data class ReceiveShared(val text: String) : TimerAction()
    data object StartWithShared : TimerAction()
    data object DismissShared : TimerAction()
    data object StillWorkingKeepGoing : TimerAction()
    data object StillWorkingEndNow : TimerAction()
    data object StillWorkingEndAtLastActivity : TimerAction()
    data class UndoInterruption(val id: String) : TimerAction()
    data class RestoreWaypoint(val deleted: DeletedWaypoint) : TimerAction()
}
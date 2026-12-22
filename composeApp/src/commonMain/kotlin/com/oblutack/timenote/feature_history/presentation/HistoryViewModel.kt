package com.oblutack.timenote.feature_history.presentation

import com.oblutack.timenote.feature_history.domain.HistoryFilter
import com.oblutack.timenote.feature_history.domain.nextMinRating
import com.oblutack.timenote.feature_history.domain.nextOutcomeFilter
import com.oblutack.timenote.feature_history.domain.DateFilter
import com.oblutack.timenote.feature_history.domain.BulkDelete
import com.oblutack.timenote.feature_history.domain.branchesOutside
import com.oblutack.timenote.feature_history.domain.shouldPinAll
import com.oblutack.timenote.feature_history.domain.tagCoverage
import com.oblutack.timenote.feature_history.domain.tagsAfterBulkToggle
import com.oblutack.timenote.feature_history.domain.trashMessage
import com.oblutack.timenote.data.repository.UndoDelete
import androidx.lifecycle.ViewModel
import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.core.backupReminderDue
import com.oblutack.timenote.core.describeBackupReminder
import kotlinx.coroutines.flow.combine
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.toLocalDateTime
import com.oblutack.timenote.feature_history.domain.DailySummary
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.getCurrentTimeMillis
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import com.oblutack.timenote.feature_timer.domain.AudioPlayer
import com.oblutack.timenote.feature_timer.domain.PlaybackProgress
import com.oblutack.timenote.feature_timer.domain.nextPlaybackSpeed
import com.oblutack.timenote.feature_timer.domain.AudioRecorder
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.core.AudioFiles
import com.oblutack.timenote.sync.AudioFetcher
import com.oblutack.timenote.sync.FetchResult
import com.oblutack.timenote.drive.RemoteException
import com.oblutack.timenote.core.audioFileName
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SortOption(val displayName: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    LONGEST("Longest Duration"),
    SHORTEST("Shortest Duration")
}

/** Delete requests for the same session closer together than this are one request. */
private const val DUPLICATE_DELETE_WINDOW_MS = 1_500L

class HistoryViewModel(
    private val sessionRepository: SessionRepository,
    private val audioPlayer: AudioPlayer,
    private val audioRecorder: AudioRecorder,
    private val audioFiles: AudioFiles,
    /** Downloads voice memos recorded on other devices; null when cloud sync is not available. */
    private val audioFetcher: AudioFetcher? = null,
    /** For the backup reminder; null in tests that do not need it. */
    private val settings: SettingsRepository? = null,
    private val now: () -> Long = ::getCurrentTimeMillis
) : ViewModel() {
    val sessions = sessionRepository.timenotes

    // --- BACKUP REMINDER: text to show when sync is off and the last backup is old, else null ---
    val backupReminder: StateFlow<String?> = if (settings == null) MutableStateFlow(null) else combine(
        sessions, settings.lastBackupAtFlow, settings.backupReminderDismissedAtFlow, settings.syncEnabledFlow
    ) { notes, lastBackupAt, dismissedAt, syncOn ->
        val at = now()
        val oldest = notes.map { it.createdAt }.filter { it > 0 }.minOrNull()
        if (backupReminderDue(at, lastBackupAt, oldest, dismissedAt, syncOn, notes.size)) describeBackupReminder(at, lastBackupAt) else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun dismissBackupReminder() {
        val store = settings ?: return
        viewModelScope.launch { store.dismissBackupReminder(now()) }
    }

    val heatmapData: StateFlow<Map<String, Int>> = sessions.map { allSessions ->
        val map = mutableMapOf<String, Int>()
        allSessions.forEach { session ->
            // Safely convert the timestamp to a local date string
            val instant = Instant.fromEpochMilliseconds(
                if (session.createdAt > 0L) session.createdAt else now()
            )
            val dateStr = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()

            // Add this session's active time to that day's total
            map[dateStr] = (map[dateStr] ?: 0) + session.activeSeconds
        }
        map
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // --- STREAK TRACKING ---
    val streaks: StateFlow<Pair<Int, Int>> = heatmapData.map { data ->
        val activeDates = data.filter { it.value > 0 }.keys
            .map { LocalDate.parse(it) }
            .toSet()
        val today = Instant.fromEpochMilliseconds(now())
            .toLocalDateTime(TimeZone.currentSystemDefault()).date
        com.oblutack.timenote.core.calculateStreaks(activeDates, today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Pair(0, 0))

    // --- DAILY SUMMARY STATE ---
    private val _selectedDailySummary = MutableStateFlow<DailySummary?>(null)
    val selectedDailySummary = _selectedDailySummary.asStateFlow()

    fun selectDateForSummary(date: LocalDate) {
        val sessionsOnDate = sessions.value.filter { session ->
            val instant = Instant.fromEpochMilliseconds(
                if (session.createdAt > 0L) session.createdAt else now()
            )
            instant.toLocalDateTime(TimeZone.currentSystemDefault()).date == date
        }

        if (sessionsOnDate.isEmpty()) {
            _selectedDailySummary.value = DailySummary(date, 0, 0, null)
            return
        }

        val totalSecs = sessionsOnDate.sumOf { it.activeSeconds }
        val count = sessionsOnDate.size

        // Find the most used tag on that day!
        val topTag = sessionsOnDate.flatMap { it.tags }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }?.key

        _selectedDailySummary.value = DailySummary(date, totalSecs, count, topTag)
    }

    fun closeDailySummary() {
        _selectedDailySummary.value = null
    }

    val folders = sessionRepository.folders
    val tags = sessionRepository.tags

    /** Texts that lost a merge between devices (see sync); shown as a banner on the note. */
    val textConflicts = sessionRepository.textConflicts
    fun restoreTextConflict(noteId: String, textHash: String) = sessionRepository.restoreTextConflict(noteId, textHash)
    fun dismissTextConflict(noteId: String, textHash: String) = sessionRepository.dismissTextConflict(noteId, textHash)

    // --- FILTER & SORT STATE ---
    private val _selectedFilterTags = MutableStateFlow<Set<String>>(emptySet())
    val selectedFilterTags = _selectedFilterTags.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.NEWEST)
    val sortOption = _sortOption.asStateFlow()

    fun toggleFilterTag(tagId: String) {
        val current = _selectedFilterTags.value.toMutableSet()
        if (current.contains(tagId)) current.remove(tagId) else current.add(tagId)
        _selectedFilterTags.value = current
    }

    fun clearTagFilters() {
        _selectedFilterTags.value = emptySet()
    }

    // --- the filter bar: everything but the tags (above) and the search words (below) ---
    private val _filter = MutableStateFlow(HistoryFilter())
    val filter = _filter.asStateFlow()

    fun setDateFilter(date: DateFilter) { _filter.value = _filter.value.copy(date = date) }

    fun setFolderFilter(folderId: String?) { _filter.value = _filter.value.copy(folderId = folderId) }

    fun toggleHasNotes() { _filter.value = _filter.value.copy(hasNotes = !_filter.value.hasNotes) }

    fun toggleHasVoice() { _filter.value = _filter.value.copy(hasVoice = !_filter.value.hasVoice) }

    fun toggleHasBranches() { _filter.value = _filter.value.copy(hasBranches = !_filter.value.hasBranches) }

    fun cycleOutcomeFilter() { _filter.value = _filter.value.copy(outcome = nextOutcomeFilter(_filter.value.outcome)) }

    fun cycleMinRating() { _filter.value = _filter.value.copy(minRating = nextMinRating(_filter.value.minRating)) }

    fun togglePinnedOnly() { _filter.value = _filter.value.copy(pinnedOnly = !_filter.value.pinnedOnly) }

    /** Takes every filter and the search words off, so the whole list shows. */
    fun clearAllFilters() {
        _filter.value = HistoryFilter()
        _selectedFilterTags.value = emptySet()
        _searchQuery.value = ""
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }
    // NEW: Trigger the deletion!
    fun deleteTimenote(id: String) {
        sessionRepository.deleteTimenote(id)
    }

    fun saveFolder(id: String? = null, name: String, description: String? = null, color: Color) { // <-- NEW PARAM
        val currentTime = now()
        val folderToSave = if (id == null) {
            ProjectFolder(
                id = newId(),
                name = name,
                description = description, // <-- PASSED IN
                color = color,
                createdAt = currentTime
            )
        } else {
            // Start from the stored folder so fields the editor does not show (pinned, ...) are kept
            val existing = folders.value.find { it.id == id }
            existing?.copy(name = name, description = description, color = color)
                ?: ProjectFolder(id = id, name = name, description = description, color = color, createdAt = currentTime)
        }
        sessionRepository.saveFolder(folderToSave)
    }

    fun deleteFolder(id: String) {
        // We need to implement sessionRepository.deleteFolder first but let's assume it exists or will be added
        sessionRepository.deleteFolder(id)
    }

    // --- AUDIO PLAYER STATE ---
    private val _playingAudioPath = MutableStateFlow<String?>(null)
    val playingAudioPath = _playingAudioPath.asStateFlow()
    private val _recordingTimenoteId = MutableStateFlow<String?>(null)
    val recordingTimenoteId = _recordingTimenoteId.asStateFlow()
    // Voice memos recorded on another device are downloaded when first played
    private val _downloadingAudio = MutableStateFlow<Set<String>>(emptySet())
    val downloadingAudio = _downloadingAudio.asStateFlow()
    private val _audioMessage = MutableStateFlow<String?>(null)
    val audioMessage = _audioMessage.asStateFlow()

    fun dismissAudioMessage() { _audioMessage.value = null }

    // The clip that is loaded (playing or paused), how far it is, the speed and the lengths of clips seen so far
    private val _activeAudioPath = MutableStateFlow<String?>(null)
    val activeAudioPath = _activeAudioPath.asStateFlow()
    private val _playbackProgress = MutableStateFlow(PlaybackProgress())
    val playbackProgress = _playbackProgress.asStateFlow()
    private val _playbackSpeed = MutableStateFlow(1f)
    val playbackSpeed = _playbackSpeed.asStateFlow()
    private val _clipLengths = MutableStateFlow<Map<String, Int>>(emptyMap())
    val clipLengths = _clipLengths.asStateFlow()

    /** Called by the screen a few times a second while a clip plays. */
    fun refreshPlaybackProgress() {
        if (_activeAudioPath.value == null) return
        _playbackProgress.value = PlaybackProgress(audioPlayer.positionMillis(), audioPlayer.durationMillis())
    }

    /** [fraction] 0..1 of the loaded clip. */
    fun seekAudio(fraction: Float) {
        if (_activeAudioPath.value == null) return
        val duration = audioPlayer.durationMillis()
        if (duration <= 0) return
        audioPlayer.seekTo((duration * fraction.coerceIn(0f, 1f)).toInt())
        refreshPlaybackProgress()
    }

    fun cyclePlaybackSpeed() {
        val next = nextPlaybackSpeed(_playbackSpeed.value)
        _playbackSpeed.value = next
        audioPlayer.setSpeed(next)
    }

    /** Reads a clip's length for the label on its button (only for files that are on this device). */
    fun loadClipLength(audioRef: String) {
        if (audioRef in _clipLengths.value || !audioFiles.isPresent(audioRef)) return
        val length = audioPlayer.lengthOf(audioFiles.resolve(audioRef)) ?: return
        _clipLengths.update { it + (audioRef to length) }
    }

    /** [audioRef] is what the database stores (a file name, or a legacy absolute path). */
    fun playAudio(audioRef: String) {
        val player = audioPlayer

        if (_playingAudioPath.value == audioRef && player.isPlaying()) {
            player.pause()
            _playingAudioPath.value = null
            return
        }

        val fetcher = audioFetcher
        if (fetcher != null && !audioFiles.isPresent(audioRef)) {
            if (audioRef in _downloadingAudio.value) return
            _downloadingAudio.update { it + audioRef }
            _audioMessage.value = null
            viewModelScope.launch {
                val result = fetcher.fetch(audioFileName(audioRef))
                _downloadingAudio.update { it - audioRef }
                when (result) {
                    FetchResult.Ready -> startPlayback(audioRef)
                    FetchResult.NotInCloud -> _audioMessage.value =
                        "This voice memo is not on this device and not in your cloud copy (yet). " +
                            "It may have been recorded on another device that has not uploaded it."
                    is FetchResult.Failed -> _audioMessage.value =
                        if (result.error is RemoteException.NeedsSignIn || result.error is RemoteException.Unauthorized)
                            "Connect Google Drive again to download this voice memo."
                        else "The voice memo could not be downloaded. Check your connection and try again."
                }
            }
            return
        }
        startPlayback(audioRef)
    }

    private fun startPlayback(audioRef: String) {
        // Marked BEFORE starting: a file that cannot be played reports "finished" straight away, and that must
        // be what the screen ends up showing (otherwise it would stay on "pause" for a memo that never played)
        // another clip than the loaded one: drop the loaded one first, so a paused clip is never resumed by mistake
        if (_activeAudioPath.value != audioRef) {
            audioPlayer.stop()
            _playbackProgress.value = PlaybackProgress()
        }
        _playingAudioPath.value = audioRef
        _activeAudioPath.value = audioRef
        audioPlayer.setSpeed(_playbackSpeed.value)
        audioPlayer.play(audioFiles.resolve(audioRef)) {
            _playingAudioPath.value = null // Resets the UI back to "Play" when finished!
            _activeAudioPath.value = null
            _playbackProgress.value = PlaybackProgress()
        }
    }

    fun stopAudio() {
        audioPlayer.stop()
        _playingAudioPath.value = null
        _activeAudioPath.value = null
        _playbackProgress.value = PlaybackProgress()
    }

    // True after a recording could not start (e.g. no microphone permission); cleared on the next attempt
    private val _micUnavailable = MutableStateFlow(false)
    val micUnavailable = _micUnavailable.asStateFlow()

    fun startRecordingForTimenote(timenoteId: String) {
        val started = audioRecorder.startRecording("SessionMemo_$timenoteId")
        _micUnavailable.value = !started
        if (started) _recordingTimenoteId.value = timenoteId
    }

    fun stopRecordingForTimenote() {
        val timenoteId = _recordingTimenoteId.value ?: return
        val savedPath = audioRecorder.stopRecording()

        _recordingTimenoteId.value = null

        if (savedPath != null) {
            sessionRepository.addVoiceNote(timenoteId, audioFiles.toRef(savedPath))
        }
    }

    fun deleteVoiceNote(timenoteId: String, pathToDelete: String) {
        if (_activeAudioPath.value == pathToDelete) stopAudio()
        sessionRepository.removeVoiceNote(timenoteId, pathToDelete)
    }

    fun toggleFolderPin(id: String) {
        sessionRepository.toggleFolderPin(id)
    }

    /**
     * A copy of a session to start from: the same title (with "(copy)"), folder, tags and description, but no time, no
     * timeline and no voice memos. Returns the id of the copy.
     */
    fun duplicateTimenote(id: String): String? {
        val source = sessionRepository.timenotes.value.find { it.id == id } ?: return null
        val copy = source.copy(
            id = newId(),
            title = "${source.title.ifBlank { "Untitled Session" }} (copy)",
            duration = "00:00:00",
            activeSeconds = 0,
            pauseSeconds = 0,
            createdAt = now(),
            timelineEvents = emptyList(),
            voiceNotes = emptyList(),
            audioPath = null,
            parentTimenoteId = null,
            parentWaypointId = null,
            isPinned = false
        )
        sessionRepository.saveTimenote(copy)
        return copy.id
    }

    fun toggleTimenotePin(id: String) {
        sessionRepository.toggleTimenotePin(id)
    }

    // --- UNDO AFTER A DELETE ---
    /** What the app offers to bring back: the notes that were just moved to the trash. */
    val undoDelete = sessionRepository.undoOffers

    fun restoreTimenotes(ids: List<String>) {
        ids.forEach { sessionRepository.restoreTimenote(it) }
    }

    // --- DELETE CASCADER STATE ---
    private val _sessionPendingDelete = MutableStateFlow<Timenote?>(null)
    val sessionPendingDelete = _sessionPendingDelete.asStateFlow()

    private val _descendantCount = MutableStateFlow(0)
    val descendantCount = _descendantCount.asStateFlow()

    // A swipe can report the same delete more than once; one swipe must be one delete (and one Undo offer)
    private var lastDeleteRequest: Pair<String, Long>? = null

    fun requestDelete(session: Timenote) {
        val at = now()
        val last = lastDeleteRequest
        if (last != null && last.first == session.id && at - last.second < DUPLICATE_DELETE_WINDOW_MS) return
        lastDeleteRequest = session.id to at

        val descendants = sessionRepository.getDescendantIds(session.id)
        if (descendants.isNotEmpty()) {
            // It has children! Pause and ask the user.
            _descendantCount.value = descendants.size
            _sessionPendingDelete.value = session
        } else {
            // No children: delete right away, with a way back
            sessionRepository.deleteTimenote(session.id)
            sessionRepository.offerUndo(UndoDelete("\"${session.title.ifBlank { "Untitled" }}\" moved to trash", listOf(session.id)))
        }
    }

    fun confirmDelete(cascade: Boolean) {
        val session = _sessionPendingDelete.value ?: return
        if (cascade) {
            val ids = listOf(session.id) + sessionRepository.getDescendantIds(session.id)
            sessionRepository.cascadeSoftDeleteTimenote(session.id)
            sessionRepository.offerUndo(UndoDelete("${ids.size} sessions moved to trash", ids))
        } else {
            sessionRepository.deleteAndOrphanChildren(session.id)
        }
        cancelDelete()
    }

    fun cancelDelete() {
        _sessionPendingDelete.value = null
        _descendantCount.value = 0
    }

    // --- SELECTING SEVERAL SESSIONS (long-press starts it; it ends when the last one is deselected or an action ran) ---
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds = _selectedIds.asStateFlow()

    fun toggleSelected(id: String) {
        _selectedIds.update { if (id in it) it - id else it + id }
    }

    fun selectAll(ids: Collection<String>) {
        _selectedIds.value = ids.toSet()
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    /** The selected sessions that still exist (one may have been deleted on another device meanwhile). */
    private fun selectedSessions(): List<Timenote> {
        val ids = _selectedIds.value
        return sessions.value.filter { it.id in ids }
    }

    /** Pins all the selected sessions, or unpins them all when every one is pinned already. */
    fun pinSelected() {
        val chosen = selectedSessions()
        if (chosen.isEmpty()) return
        sessionRepository.setTimenotesPinned(chosen.map { it.id }.toSet(), pinned = shouldPinAll(chosen))
        clearSelection()
    }

    /** Swipe right on one session. */
    fun togglePinOf(session: Timenote) {
        sessionRepository.toggleTimenotePin(session.id)
    }

    fun moveSelectedToFolder(folderId: String?) {
        selectedSessions().forEach { sessionRepository.assignFolderToTimenote(it.id, folderId) }
        clearSelection()
    }

    /** Puts [tag] on every selected session, or takes it off them all when every one has it. The selection stays. */
    fun toggleTagOnSelected(tag: com.oblutack.timenote.feature_history.domain.TimenoteFolder) {
        val chosen = selectedSessions()
        val coverage = tagCoverage(chosen, tag.id)
        chosen.forEach { sessionRepository.updateTimenoteTags(it.id, tagsAfterBulkToggle(it, tag, coverage)) }
    }

    // Asked when a selected session has branches that are not selected
    private val _bulkPendingDelete = MutableStateFlow<BulkDelete?>(null)
    val bulkPendingDelete = _bulkPendingDelete.asStateFlow()

    /** Moves the selected sessions to the trash with one Undo; asks first when branches would be left behind. */
    fun requestDeleteSelected() {
        val chosen = selectedSessions()
        if (chosen.isEmpty()) return
        val ids = chosen.map { it.id }.toSet()
        val outside = branchesOutside(sessions.value, ids)
        if (outside.isNotEmpty()) {
            _bulkPendingDelete.value = BulkDelete(ids, outside.size)
            return
        }
        sessionRepository.deleteTimenotes(ids, keepBranches = false)
        sessionRepository.offerUndo(UndoDelete(trashMessage(chosen, ids.size), ids.toList()))
        clearSelection()
    }

    /** [cascade]: delete the branches too (with Undo); otherwise only the selected sessions, and the branches become roots. */
    fun confirmDeleteSelected(cascade: Boolean) {
        val pending = _bulkPendingDelete.value ?: return
        if (cascade) {
            val all = pending.ids + branchesOutside(sessions.value, pending.ids)
            sessionRepository.deleteTimenotes(all, keepBranches = false)
            sessionRepository.offerUndo(UndoDelete("${all.size} sessions moved to trash", all.toList()))
        } else {
            sessionRepository.deleteTimenotes(pending.ids, keepBranches = true)
        }
        _bulkPendingDelete.value = null
        clearSelection()
    }

    fun cancelDeleteSelected() {
        _bulkPendingDelete.value = null
    }

    // --- GRAPH SCREEN STATE ---
    private val _selectedGraphNodeId = MutableStateFlow<String?>(null)
    val selectedGraphNodeId = _selectedGraphNodeId.asStateFlow()

    fun selectGraphNode(id: String?) {
        _selectedGraphNodeId.value = id
    }

    // Mathematically calculates the total time of a node + ALL descendants
    fun calculateFamilyTime(nodeId: String): String {
        val allNotes = sessions.value
        val descendants = sessionRepository.getDescendantIds(nodeId)

        // Find the parent + all children
        val familyNodes = allNotes.filter { it.id == nodeId || descendants.contains(it.id) }

        return com.oblutack.timenote.core.formatDuration(familyNodes.sumOf { it.activeSeconds })
    }
}
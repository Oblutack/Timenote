package com.oblutack.timenote.testutil

import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.oblutack.timenote.data.database.FolderEntity
import com.oblutack.timenote.data.repository.DefaultTagsState
import com.oblutack.timenote.data.database.TagEntity
import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.data.database.TimenoteEntity
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_timer.domain.AudioPlayer
import com.oblutack.timenote.feature_timer.domain.AudioRecorder
import com.oblutack.timenote.feature_timer.domain.SessionNotification
import com.oblutack.timenote.feature_timer.domain.TimerServiceManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import com.oblutack.timenote.data.database.FieldVersionEntity
import com.oblutack.timenote.data.database.NoteConflictEntity
import com.oblutack.timenote.data.database.PendingRemoteDeleteEntity
import com.oblutack.timenote.data.database.SyncStateEntity
import com.oblutack.timenote.data.repository.DeviceIdSource
import com.oblutack.timenote.sync.SyncCheckpoint

/** In-memory TimenoteDao that mirrors the ordering and soft-delete rules of the real queries. */
class FakeTimenoteDao : TimenoteDao {
    private val notes = MutableStateFlow<List<TimenoteEntity>>(emptyList())
    private val tags = MutableStateFlow<List<TagEntity>>(emptyList())
    private val folders = MutableStateFlow<List<FolderEntity>>(emptyList())
    val fieldVersions = mutableListOf<FieldVersionEntity>()
    val pendingRemoteDeletes = mutableListOf<PendingRemoteDeleteEntity>()
    val syncStates = mutableListOf<SyncStateEntity>()
    private val conflicts = MutableStateFlow<List<NoteConflictEntity>>(emptyList())
    /** Everything that was still in the table at the moment each hard delete ran, to check ordering. */
    val pendingAtHardDelete = mutableListOf<List<PendingRemoteDeleteEntity>>()

    private fun updateNote(id: String, change: (TimenoteEntity) -> TimenoteEntity) {
        notes.value = notes.value.map { if (it.id == id) change(it) else it }
    }

    private fun updateFolder(id: String, change: (FolderEntity) -> FolderEntity) {
        folders.value = folders.value.map { if (it.id == id) change(it) else it }
    }

    // --- timenotes ---
    override suspend fun insertTimenote(timenote: TimenoteEntity) {
        notes.value = notes.value.filter { it.id != timenote.id } + timenote
    }
    override fun getAllActiveTimenotes(): Flow<List<TimenoteEntity>> =
        notes.map { list -> list.filter { !it.isDeleted }.sortedByDescending { it.createdAt } }
    override fun getDeletedTimenotes(): Flow<List<TimenoteEntity>> =
        notes.map { list -> list.filter { it.isDeleted }.sortedByDescending { it.deletedAt } }
    override suspend fun softDeleteTimenote(id: String, timestamp: Long) =
        updateNote(id) { it.copy(isDeleted = true, deletedAt = timestamp, updatedAt = timestamp) }
    override suspend fun restoreTimenote(id: String, updatedAt: Long) =
        updateNote(id) { it.copy(isDeleted = false, deletedAt = null, updatedAt = updatedAt) }
    override suspend fun hardDeleteTimenote(id: String) {
        pendingAtHardDelete += pendingRemoteDeletes.toList()
        notes.value = notes.value.filter { it.id != id }
    }
    override suspend fun updateTimenoteTitle(id: String, title: String, updatedAt: Long) =
        updateNote(id) { it.copy(title = title, updatedAt = updatedAt) }
    override suspend fun updateTimenoteDescription(id: String, description: String, updatedAt: Long) =
        updateNote(id) { it.copy(description = description, updatedAt = updatedAt) }
    override suspend fun updateTimenoteReview(id: String, intention: String?, outcome: String?, rating: Int?, reflection: String?, updatedAt: Long) =
        updateNote(id) { it.copy(intention = intention, intentionOutcome = outcome, rating = rating, reflection = reflection, updatedAt = updatedAt) }
    override suspend fun updateTimenoteEnergy(id: String, energy: Int?, updatedAt: Long) =
        updateNote(id) { it.copy(energy = energy, updatedAt = updatedAt) }
    override suspend fun updateTimenoteTiming(
        id: String, createdAt: Long, activeSeconds: Int, pauseSeconds: Int, duration: String,
        timelineEventsJson: String, voiceNotesJson: String, updatedAt: Long
    ) = updateNote(id) {
        it.copy(
            createdAt = createdAt, activeSeconds = activeSeconds, pauseSeconds = pauseSeconds, duration = duration,
            timelineEventsJson = timelineEventsJson, voiceNotesJson = voiceNotesJson, updatedAt = updatedAt
        )
    }
    override suspend fun updateTimenoteFolder(id: String, folderId: String?, updatedAt: Long) =
        updateNote(id) { it.copy(folderId = folderId, updatedAt = updatedAt) }
    override suspend fun updateTimenoteTags(id: String, tagsJson: String, updatedAt: Long) =
        updateNote(id) { it.copy(tagsJson = tagsJson, updatedAt = updatedAt) }
    override suspend fun updateTimenoteVoiceNotes(id: String, voiceNotesJson: String, updatedAt: Long) =
        updateNote(id) { it.copy(voiceNotesJson = voiceNotesJson, updatedAt = updatedAt) }
    override suspend fun updateTimenoteTimelineEvents(id: String, timelineEventsJson: String) =
        updateNote(id) { it.copy(timelineEventsJson = timelineEventsJson) }
    override suspend fun updateTimenoteTimelineEventsAt(id: String, timelineEventsJson: String, updatedAt: Long) =
        updateNote(id) { it.copy(timelineEventsJson = timelineEventsJson, updatedAt = updatedAt) }
    override suspend fun getAllTimenotesOnce(): List<TimenoteEntity> = notes.value
    override suspend fun orphanTimenote(id: String, updatedAt: Long) =
        updateNote(id) { it.copy(parentTimenoteId = null, parentWaypointId = null, updatedAt = updatedAt) }
    override suspend fun reconnectTimenote(id: String, parentId: String, waypointId: String?, updatedAt: Long) =
        updateNote(id) { it.copy(parentTimenoteId = parentId, parentWaypointId = waypointId, updatedAt = updatedAt) }
    override suspend fun updateTimenotePin(id: String, isPinned: Boolean, updatedAt: Long) =
        updateNote(id) { it.copy(isPinned = isPinned, updatedAt = updatedAt) }

    // --- tags ---
    override suspend fun insertTag(tag: TagEntity) {
        tags.value = tags.value.filter { it.id != tag.id } + tag
    }
    override suspend fun softDeleteTag(id: String, timestamp: Long) {
        tags.value = tags.value.map { if (it.id == id) it.copy(isDeleted = true, deletedAt = timestamp, updatedAt = timestamp) else it }
    }
    override fun getAllTags(): Flow<List<TagEntity>> = tags.map { list -> list.filter { !it.isDeleted }.sortedBy { it.name } }
    /** Includes soft-deleted tags (the real table keeps them as tombstones). */
    fun allTagRows(): List<TagEntity> = tags.value

    // --- folders ---
    override suspend fun insertFolder(folder: FolderEntity) {
        folders.value = folders.value.filter { it.id != folder.id } + folder
    }
    override fun getAllActiveFolders(): Flow<List<FolderEntity>> =
        folders.map { list -> list.filter { !it.isDeleted }.sortedByDescending { it.createdAt } }
    override fun getDeletedFolders(): Flow<List<FolderEntity>> =
        folders.map { list -> list.filter { it.isDeleted }.sortedByDescending { it.deletedAt } }
    override suspend fun softDeleteFolder(id: String, timestamp: Long) =
        updateFolder(id) { it.copy(isDeleted = true, deletedAt = timestamp, updatedAt = timestamp) }
    override suspend fun restoreFolder(id: String, updatedAt: Long) =
        updateFolder(id) { it.copy(isDeleted = false, deletedAt = null, updatedAt = updatedAt) }
    override suspend fun hardDeleteFolder(id: String) {
        pendingAtHardDelete += pendingRemoteDeletes.toList()
        folders.value = folders.value.filter { it.id != id }
    }
    override suspend fun updateFolderPin(id: String, isPinned: Boolean, updatedAt: Long) =
        updateFolder(id) { it.copy(isPinned = isPinned, updatedAt = updatedAt) }

    override suspend fun getTimenoteOnce(id: String): TimenoteEntity? = notes.value.find { it.id == id }
    override suspend fun getFolderOnce(id: String): FolderEntity? = folders.value.find { it.id == id }
    override suspend fun getTagOnce(id: String): TagEntity? = tags.value.find { it.id == id }
    override suspend fun getAllFoldersOnce(): List<FolderEntity> = folders.value
    override suspend fun getAllTagsOnce(): List<TagEntity> = tags.value
    override suspend fun getAllFieldVersions(): List<FieldVersionEntity> = fieldVersions.toList()

    // --- sync bookkeeping ---
    override suspend fun upsertFieldVersion(version: FieldVersionEntity) {
        fieldVersions.removeAll { it.entityKind == version.entityKind && it.entityId == version.entityId && it.field == version.field }
        fieldVersions += version
    }
    override suspend fun getFieldVersions(kind: String, id: String) =
        fieldVersions.filter { it.entityKind == kind && it.entityId == id }
    override suspend fun deleteFieldVersions(kind: String, id: String) {
        fieldVersions.removeAll { it.entityKind == kind && it.entityId == id }
    }
    override suspend fun insertPendingRemoteDelete(pending: PendingRemoteDeleteEntity) {
        pendingRemoteDeletes.removeAll { it.entityKind == pending.entityKind && it.entityId == pending.entityId }
        pendingRemoteDeletes += pending
    }
    override suspend fun getPendingRemoteDeletes() = pendingRemoteDeletes.toList()
    override suspend fun deletePendingRemoteDelete(kind: String, id: String) {
        pendingRemoteDeletes.removeAll { it.entityKind == kind && it.entityId == id }
    }
    override suspend fun insertConflict(conflict: NoteConflictEntity) {
        if (conflicts.value.none { it.noteId == conflict.noteId && it.textHash == conflict.textHash }) conflicts.value = conflicts.value + conflict
    }
    override fun getAllConflicts(): Flow<List<NoteConflictEntity>> = conflicts.map { list -> list.sortedByDescending { it.detectedAt } }
    override suspend fun getConflictsFor(noteId: String) = conflicts.value.filter { it.noteId == noteId }
    override suspend fun deleteConflict(noteId: String, textHash: String) {
        conflicts.value = conflicts.value.filterNot { it.noteId == noteId && it.textHash == textHash }
    }
    override suspend fun deleteConflictsFor(noteId: String) {
        conflicts.value = conflicts.value.filterNot { it.noteId == noteId }
    }
    override suspend fun hardDeleteTag(id: String) { tags.value = tags.value.filter { it.id != id } }
    override suspend fun deleteRemovedMembershipsOlderThan(cutoff: Long) {
        fieldVersions.removeAll { !it.present && it.updatedAt < cutoff }
    }
    override suspend fun clearSyncStates() { syncStates.clear() }
    override suspend fun clearPendingRemoteDeletes() { pendingRemoteDeletes.clear() }
    override suspend fun upsertSyncState(state: SyncStateEntity) {
        syncStates.removeAll { it.entityKind == state.entityKind && it.entityId == state.entityId }
        syncStates += state
    }
    override suspend fun getAllSyncStates() = syncStates.toList()
    override suspend fun deleteSyncState(kind: String, id: String) {
        syncStates.removeAll { it.entityKind == kind && it.entityId == id }
    }
}

/** In-memory DataStore: applies transforms immediately, no files involved. */
class FakeDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

/** In-memory stand-in for the persisted "default tags were already created" flag. */
class FakeCheckpoint(var token: String? = null, var account: String? = null) : SyncCheckpoint {
    override suspend fun pageToken() = token
    override suspend fun savePageToken(token: String?) { this.token = token }
    override suspend fun linkedAccount() = account
    override suspend fun saveLinkedAccount(account: String?) { this.account = account }
}

class FakeDeviceId(private val id: String = "test-device") : DeviceIdSource {
    override suspend fun deviceId() = id
}

class FakeDefaultTagsState(var seeded: Boolean = false) : DefaultTagsState {
    override suspend fun isSeeded() = seeded
    override suspend fun markSeeded() { seeded = true }
}

class FakeTimerServiceManager : TimerServiceManager {
    override var supportsLiveUpdate = false
    var startCalls = 0
    var stopCalls = 0
    val notifications = mutableListOf<SessionNotification>()
    val scheduledChecks = mutableListOf<Long>()
    var cancelCheckCalls = 0

    override fun scheduleForgottenCheck(delayMillis: Long) { scheduledChecks += delayMillis }
    override fun cancelForgottenCheck() { cancelCheckCalls++ }

    data class BlockEnd(val delayMillis: Long, val title: String, val minutes: Int)
    val scheduledBlockEnds = mutableListOf<BlockEnd>()
    var cancelBlockCalls = 0
    val announcedBlocks = mutableListOf<Pair<String, Int>>()
    override fun scheduleBlockEnd(delayMillis: Long, title: String, minutes: Int) { scheduledBlockEnds += BlockEnd(delayMillis, title, minutes) }
    override fun cancelBlockEnd() { cancelBlockCalls++ }
    override fun announceBlockEnd(title: String, minutes: Int) { announcedBlocks += title to minutes }

    val scheduledBreakEnds = mutableListOf<BlockEnd>()
    var cancelBreakCalls = 0
    val announcedBreaks = mutableListOf<Pair<String, Int>>()
    override fun scheduleBreakEnd(delayMillis: Long, title: String, minutes: Int) { scheduledBreakEnds += BlockEnd(delayMillis, title, minutes) }
    override fun cancelBreakEnd() { cancelBreakCalls++ }
    override fun announceBreakEnd(title: String, minutes: Int) { announcedBreaks += title to minutes }

    val endUndoOffers = mutableListOf<Pair<String, String>>()
    var cancelEndUndoCalls = 0
    override fun offerEndUndo(title: String, activeText: String) { endUndoOffers += title to activeText }
    override fun cancelEndUndo() { cancelEndUndoCalls++ }

    override fun startService() { startCalls++ }
    override fun stopService() { stopCalls++ }
    override fun updateNotification(notification: SessionNotification) {
        notifications += notification
    }
}

class FakeAudioRecorder : AudioRecorder {
    var lastFileName: String? = null
    var recording = false
    /** Set to false to simulate a missing microphone permission. */
    var canRecord = true

    override fun startRecording(fileName: String): Boolean {
        if (!canRecord) return false
        lastFileName = fileName
        recording = true
        return true
    }
    override fun stopRecording(): String? {
        recording = false
        return lastFileName?.let { "/fake/$it.m4a" }
    }
}

class FakeAudioPlayer : AudioPlayer {
    /** Simulates a file that cannot be played: the completion callback fires immediately, as the real player does. */
    var failImmediately = false
    var playing = false
    var lastPlayed: String? = null
    private var onComplete: () -> Unit = {}

    override fun play(filePath: String, onComplete: () -> Unit) {
        lastPlayed = filePath
        this.onComplete = onComplete
        playing = true
        if (failImmediately) { playing = false; onComplete() }
    }
    override fun pause() { playing = false }
    override fun stop() { playing = false; position = 0; stops++ }
    override fun isPlaying() = playing
    var position = 0
    var duration = 60_000
    var currentSpeed = 1f
    val lengths = mutableMapOf<String, Int>()
    override fun positionMillis() = position
    override fun durationMillis() = duration
    override fun seekTo(millis: Int) { position = millis }
    override fun setSpeed(speed: Float) { currentSpeed = speed }
    override fun lengthOf(filePath: String): Int? = lengths[filePath]
    var stops = 0

    fun finishPlayback() {
        playing = false
        onComplete()
    }
}

// --- builders ---

fun testNote(
    id: String,
    parent: String? = null,
    createdAt: Long = 1_000L,
    title: String = id,
    activeSeconds: Int = 0,
    pauseSeconds: Int = 0
) = Timenote(
    id = id,
    title = title,
    description = "",
    duration = "00:00:00",
    activeSeconds = activeSeconds,
    pauseSeconds = pauseSeconds,
    createdAt = createdAt,
    tags = emptyList(),
    timelineEvents = emptyList(),
    parentTimenoteId = parent
)

fun testTag(id: String, name: String = id) = TimenoteFolder(id, name, null, 0, Color(0xFF4FA8F9))

fun testFolder(id: String, name: String = id, createdAt: Long = 1_000L) =
    ProjectFolder(id = id, name = name, color = Color(0xFF4CAF50), createdAt = createdAt)

/** A phone's Do Not Disturb: tests set [granted] and [current] and look at [changes]. */
class FakeDoNotDisturb : com.oblutack.timenote.core.DoNotDisturb {
    var granted = true
    var current = com.oblutack.timenote.core.DndLevel.Off
    val changes = mutableListOf<com.oblutack.timenote.core.DndLevel>()
    var accessScreenOpened = 0

    override fun hasAccess() = granted
    override fun level() = current
    override fun setLevel(level: com.oblutack.timenote.core.DndLevel) {
        if (!granted) return // the phone refuses without access
        current = level
        changes += level
    }
    override fun openAccessScreen() { accessScreenOpened++ }
}

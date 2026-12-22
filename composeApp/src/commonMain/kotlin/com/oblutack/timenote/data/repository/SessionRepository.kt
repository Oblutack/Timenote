package com.oblutack.timenote.data.repository

import com.oblutack.timenote.core.TRASH_RETENTION_MS
import com.oblutack.timenote.core.descendantIds
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.feature_history.domain.retimeSession
import com.oblutack.timenote.feature_history.domain.splitSession
import com.oblutack.timenote.data.database.FieldNames
import com.oblutack.timenote.data.database.FieldVersionEntity
import com.oblutack.timenote.data.database.NoteConflictEntity
import com.oblutack.timenote.feature_history.domain.TextConflict
import com.oblutack.timenote.sync.contentHash
import com.oblutack.timenote.data.database.PendingRemoteDeleteEntity
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.data.database.toDomain
import com.oblutack.timenote.data.database.toEntity
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.IntentionOutcome
import com.oblutack.timenote.feature_history.domain.MAX_ENERGY
import com.oblutack.timenote.feature_history.domain.MAX_RATING
import com.oblutack.timenote.feature_history.domain.orNullIfBlank
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_history.domain.mockFolders
import com.oblutack.timenote.getCurrentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** The write time given to the default tags: older than every real edit and every pre-tracking row (time 0). */
internal const val DEFAULT_TAG_STAMP = -1L

/**
 * Single source of truth for timenotes, folders and tags.
 *
 * Keeps in-memory StateFlows fed by the DAO's Flows and exposes fire-and-forget write operations.
 * Everything it needs (DAO, coroutine scope, clock) is passed in, so tests can use a fake DAO.
 *
 * Every write also records *when and on which device* each changed field was written (see [FieldVersionEntity]).
 * That bookkeeping is what lets sync merge edits from several devices field by field.
 */
class SessionRepository(
    private val dao: TimenoteDao,
    private val scope: CoroutineScope,
    private val defaultTags: DefaultTagsState,
    private val deviceIdSource: DeviceIdSource,
    private val now: () -> Long = ::getCurrentTimeMillis,
    /** Shared with sync, so edits and sync merges never interleave. */
    val writeLock: WriteLock = WriteLock()
) {

    private val _timenotes = MutableStateFlow<List<Timenote>>(emptyList())
    val timenotes: StateFlow<List<Timenote>> = _timenotes.asStateFlow()

    private val _tags = MutableStateFlow<List<TimenoteFolder>>(emptyList())
    val tags: StateFlow<List<TimenoteFolder>> = _tags.asStateFlow()

    private val _folders = MutableStateFlow<List<ProjectFolder>>(emptyList())
    val folders: StateFlow<List<ProjectFolder>> = _folders.asStateFlow()

    private val _deletedTimenotes = MutableStateFlow<List<Timenote>>(emptyList())
    val deletedTimenotes: StateFlow<List<Timenote>> = _deletedTimenotes.asStateFlow()

    private val _textConflicts = MutableStateFlow<List<TextConflict>>(emptyList())

    private val _deletedFolders = MutableStateFlow<List<ProjectFolder>>(emptyList())
    val deletedFolders: StateFlow<List<ProjectFolder>> = _deletedFolders.asStateFlow()

    init {
        scope.launch {
            dao.getAllActiveTimenotes().collect { entities ->
                _timenotes.value = entities.map { it.toDomain() }
            }
        }
        scope.launch {
            dao.getAllActiveFolders().collect { entities ->
                _folders.value = entities.map { it.toDomain() }
            }
        }
        scope.launch {
            dao.getAllTags().collect { entities ->
                val loadedTags = entities.map { it.toDomain() }
                if (!defaultTags.isSeeded()) {
                    if (loadedTags.isEmpty()) {
                        // First launch: create the default tags once. They are written before the flag is set,
                        // so an interruption in between simply retries instead of leaving the user with none.
                        // Stamped older than anything real (even tags from before change tracking, which count as
                        // time 0), so a tag the user created or edited always wins over a default on any device.
                        mockFolders.forEach { tag ->
                            dao.insertTag(tag.toEntity(updatedAt = 0L))
                            stamp(SyncKind.TAG, tag.id, DEFAULT_TAG_STAMP, FieldNames.TAG_ALL)
                        }
                    }
                    // Tags that already exist come from an older version: nothing to add, just remember it
                    defaultTags.markSeeded()
                    if (loadedTags.isEmpty()) return@collect // the next emission carries the new tags
                }
                _tags.value = loadedTags
            }
        }
        scope.launch {
            dao.getAllConflicts().collect { rows ->
                _textConflicts.value = rows.map { TextConflict(it.noteId, it.textHash, it.text, it.writtenAt, it.deviceId, it.detectedAt) }
            }
        }
        scope.launch {
            dao.getDeletedTimenotes().collect { entities ->
                _deletedTimenotes.value = entities.map { it.toDomain() }
            }
        }
        scope.launch {
            dao.getDeletedFolders().collect { entities ->
                _deletedFolders.value = entities.map { it.toDomain() }
            }
        }
    }

    /** Records that [fields] of an item were written at [time] by this device. */
    private suspend fun stamp(kind: String, id: String, time: Long, fields: List<String>, present: Boolean = true) {
        val device = deviceIdSource.deviceId()
        fields.forEach { dao.upsertFieldVersion(FieldVersionEntity(kind, id, it, time, device, present)) }
    }

    private val _localEdits = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    /**
     * Emits after every change the USER makes (not after changes that arrive from sync), so sync can follow
     * soon after an edit without reacting to its own work.
     */
    val localEdits: SharedFlow<Unit> = _localEdits.asSharedFlow()

    /** Runs a write in the background while holding the write lock. */
    private fun write(block: suspend () -> Unit) {
        scope.launch {
            writeLock.run(block)
            _localEdits.tryEmit(Unit)
        }
    }

    // --- TIMENOTES ---

    /** Saves a newly recorded timenote. */
    private val _undoOffers = MutableSharedFlow<UndoDelete>(extraBufferCapacity = 8)

    /** Emits after sessions were moved to the trash. The app shows the message with Undo wherever the person is. */
    val undoOffers: SharedFlow<UndoDelete> = _undoOffers.asSharedFlow()

    fun offerUndo(offer: UndoDelete) {
        _undoOffers.tryEmit(offer)
    }

    /** Adds what an import made: its folders and tags first, then its sessions, in one ordered write. Nothing existing is touched. */
    fun importSessions(folders: List<ProjectFolder>, tags: List<TimenoteFolder>, timenotes: List<Timenote>) {
        write {
            val time = now()
            folders.forEach { dao.insertFolder(it.toEntity(updatedAt = time)); stamp(SyncKind.FOLDER, it.id, time, FieldNames.FOLDER_ALL) }
            tags.forEach { dao.insertTag(it.toEntity(updatedAt = time)); stamp(SyncKind.TAG, it.id, time, FieldNames.TAG_ALL) }
            timenotes.forEach { note ->
                dao.insertTimenote(note.toEntity(updatedAt = time))
                stamp(SyncKind.NOTE, note.id, time, FieldNames.NOTE_ALL + note.tags.map { FieldNames.tag(it.id) })
            }
        }
    }

    fun saveTimenote(timenote: Timenote) {
        write { insertWithStamps(timenote, now()) }
    }

    private suspend fun insertWithStamps(timenote: Timenote, time: Long) {
        dao.insertTimenote(timenote.toEntity(updatedAt = time))
        val fields = FieldNames.NOTE_ALL +
            timenote.tags.map { FieldNames.tag(it.id) } +
            timenote.voiceNotes.map { FieldNames.voice(it) } +
            timenote.timelineEvents.filter { it.highlighted }.map { FieldNames.highlight(it.id) }
        stamp(SyncKind.NOTE, timenote.id, time, fields)
    }

    /** Writes the corrected times of [changed] over the saved session and stamps the correction as one versioned field. */
    private suspend fun applyTiming(before: Timenote, changed: Timenote, time: Long) {
        dao.updateTimenoteTiming(
            changed.id, changed.createdAt, changed.activeSeconds, changed.pauseSeconds, changed.duration,
            Json.encodeToString(changed.timelineEvents), Json.encodeToString(changed.voiceNotes), time
        )
        stamp(SyncKind.NOTE, changed.id, time, listOf(FieldNames.TIMING), present = true)
        stamp(SyncKind.NOTE, changed.id, time, (before.voiceNotes - changed.voiceNotes.toSet()).map { FieldNames.voice(it) }, present = false)
    }

    /** Moves the start and end of a saved session (see [retimeSession]); does nothing when the times make no sense. */
    fun retimeTimenote(id: String, newStartMillis: Long, newEndMillis: Long) {
        write {
            val note = getTimenoteById(id) ?: return@write
            val changed = retimeSession(note, newStartMillis, newEndMillis) ?: return@write
            applyTiming(note, changed, now())
        }
    }

    /** Cuts a saved session in two (see [splitSession]); the second part is a new session. Does nothing when the cut is not possible. */
    fun splitTimenote(id: String, atSeconds: Int) {
        write {
            val note = getTimenoteById(id) ?: return@write
            val parts = splitSession(note, atSeconds, newId()) { newId() } ?: return@write
            val time = now()
            applyTiming(note, parts.first, time)
            insertWithStamps(parts.second, time)
        }
    }

    fun deleteTimenote(id: String) {
        write { softDeleteNote(id, now()) }
    }

    private suspend fun softDeleteNote(id: String, time: Long) {
        dao.softDeleteTimenote(id, time)
        stamp(SyncKind.NOTE, id, time, listOf(FieldNames.DELETED_AT))
    }

    fun getTimenoteById(id: String): Timenote? = _timenotes.value.find { it.id == id }

    /** All children and sub-children (cycle-safe, see core/TimenoteTree.kt). */
    fun getDescendantIds(parentId: String): List<String> = descendantIds(_timenotes.value, parentId)

    /** Deletes the timenote and ALL its descendants (to the trash). */
    fun cascadeSoftDeleteTimenote(id: String) {
        write {
            val descendants = getDescendantIds(id)
            val timestamp = now()
            softDeleteNote(id, timestamp)
            descendants.forEach { childId -> softDeleteNote(childId, timestamp) }
        }
    }

    /** Deletes the timenote (to the trash) and turns its direct children into roots. */
    fun deleteAndOrphanChildren(id: String) {
        write {
            val time = now()
            _timenotes.value.filter { it.parentTimenoteId == id }.forEach { child ->
                dao.orphanTimenote(child.id, time)
                stamp(SyncKind.NOTE, child.id, time, listOf(FieldNames.PARENT_ID, FieldNames.PARENT_WAYPOINT_ID))
            }
            softDeleteNote(id, time)
        }
    }

    /**
     * Moves every one of [ids] to the trash. With [keepBranches] the branches that are not in [ids] become roots first
     * (as when one session is deleted "just this session"); otherwise [ids] is expected to hold the branches already.
     */
    fun deleteTimenotes(ids: Set<String>, keepBranches: Boolean) {
        write {
            val time = now()
            if (keepBranches) {
                _timenotes.value.filter { it.parentTimenoteId in ids && it.id !in ids }.forEach { child ->
                    dao.orphanTimenote(child.id, time)
                    stamp(SyncKind.NOTE, child.id, time, listOf(FieldNames.PARENT_ID, FieldNames.PARENT_WAYPOINT_ID))
                }
            }
            ids.forEach { softDeleteNote(it, time) }
        }
    }

    fun assignFolderToTimenote(timenoteId: String, folderId: String?) {
        write {
            val time = now()
            dao.updateTimenoteFolder(timenoteId, folderId, time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.FOLDER_ID))
        }
    }

    fun updateTimenoteDescription(timenoteId: String, newDescription: String) {
        write {
            val time = now()
            dao.updateTimenoteDescription(timenoteId, newDescription, time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.DESCRIPTION))
        }
    }

    /** Sets what a session says about itself afterwards; blank text is stored as nothing. Only the fields that changed are stamped. */
    fun updateTimenoteReview(timenoteId: String, intention: String?, outcome: IntentionOutcome?, rating: Int?, reflection: String?) {
        write {
            val time = now()
            val before = getTimenoteById(timenoteId) ?: return@write
            val newIntention = intention.orNullIfBlank()
            val newOutcome = outcome.takeIf { newIntention != null }
            val newRating = rating?.takeIf { it in 1..MAX_RATING }
            val newReflection = reflection.orNullIfBlank()
            dao.updateTimenoteReview(timenoteId, newIntention, newOutcome?.name, newRating, newReflection, time)
            val changed = buildList {
                if (before.intention != newIntention) add(FieldNames.INTENTION)
                if (before.intentionOutcome != newOutcome) add(FieldNames.INTENTION_OUTCOME)
                if (before.rating != newRating) add(FieldNames.RATING)
                if (before.reflection != newReflection) add(FieldNames.REFLECTION)
            }
            if (changed.isNotEmpty()) stamp(SyncKind.NOTE, timenoteId, time, changed)
        }
    }

    /** Sets how energetic the person felt at the start (1 to 5); anything else clears it. */
    fun updateTimenoteEnergy(timenoteId: String, energy: Int?) {
        write {
            val time = now()
            val before = getTimenoteById(timenoteId) ?: return@write
            val newEnergy = energy?.takeIf { it in 1..MAX_ENERGY }
            if (before.energy == newEnergy) return@write
            dao.updateTimenoteEnergy(timenoteId, newEnergy, time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.ENERGY))
        }
    }

    fun updateTimenoteTitle(timenoteId: String, newTitle: String) {
        write {
            val time = now()
            dao.updateTimenoteTitle(timenoteId, newTitle, time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.TITLE))
        }
    }

    fun updateTimenoteTags(timenoteId: String, newTags: List<TimenoteFolder>) {
        write {
            val time = now()
            val before = getTimenoteById(timenoteId)?.tags?.map { it.id }?.toSet() ?: emptySet()
            val after = newTags.map { it.id }.toSet()
            dao.updateTimenoteTags(timenoteId, Json.encodeToString(newTags), time)
            // Only the tags that were really added or removed are stamped, so a concurrent edit of
            // a different tag on another device is not overwritten
            stamp(SyncKind.NOTE, timenoteId, time, (after - before).map { FieldNames.tag(it) }, present = true)
            stamp(SyncKind.NOTE, timenoteId, time, (before - after).map { FieldNames.tag(it) }, present = false)
        }
    }

    // Voice notes are a JSON list, so append/remove read the current list but only write that column.
    // [ref] is the stored reference (a file name, see core/AudioFiles.kt).
    fun addVoiceNote(timenoteId: String, ref: String) {
        write {
            val note = getTimenoteById(timenoteId) ?: return@write
            val time = now()
            dao.updateTimenoteVoiceNotes(timenoteId, Json.encodeToString(note.voiceNotes + ref), time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.voice(ref)), present = true)
        }
    }

    fun removeVoiceNote(timenoteId: String, ref: String) {
        write {
            val note = getTimenoteById(timenoteId) ?: return@write
            val time = now()
            dao.updateTimenoteVoiceNotes(timenoteId, Json.encodeToString(note.voiceNotes - ref), time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.voice(ref)), present = false)
        }
    }

    /** Stars or un-stars a waypoint of a session (a key moment). Works after the session ended; syncs as its own set. */
    fun setWaypointHighlighted(timenoteId: String, eventId: String, highlighted: Boolean) {
        write {
            val note = getTimenoteById(timenoteId) ?: return@write
            val event = note.timelineEvents.firstOrNull { it.id == eventId } ?: return@write
            if (event.highlighted == highlighted) return@write
            val time = now()
            val events = note.timelineEvents.map { if (it.id == eventId) it.copy(highlighted = highlighted) else it }
            dao.updateTimenoteTimelineEventsAt(timenoteId, Json.encodeToString(events), time)
            stamp(SyncKind.NOTE, timenoteId, time, listOf(FieldNames.highlight(eventId)), present = highlighted)
        }
    }

    fun toggleTimenotePin(id: String) {
        write {
            val note = getTimenoteById(id) ?: return@write
            val time = now()
            dao.updateTimenotePin(id, !note.isPinned, time)
            stamp(SyncKind.NOTE, id, time, listOf(FieldNames.IS_PINNED))
        }
    }

    /** Pins or unpins every one of [ids] (the ones that already are as asked are left alone). */
    fun setTimenotesPinned(ids: Set<String>, pinned: Boolean) {
        write {
            val time = now()
            ids.forEach { id ->
                val note = getTimenoteById(id) ?: return@forEach
                if (note.isPinned == pinned) return@forEach
                dao.updateTimenotePin(id, pinned, time)
                stamp(SyncKind.NOTE, id, time, listOf(FieldNames.IS_PINNED))
            }
        }
    }

    // --- TAGS (no trash screen; deleting is a soft delete so it can reach other devices) ---

    fun saveTag(tag: TimenoteFolder) {
        write {
            val time = now()
            val existing = _tags.value.find { it.id == tag.id }
            dao.insertTag(tag.toEntity(updatedAt = time))
            val changed = if (existing == null) {
                FieldNames.TAG_ALL
            } else {
                buildList {
                    if (existing.name != tag.name) add(FieldNames.NAME)
                    if (existing.description != tag.description) add(FieldNames.DESCRIPTION)
                    if (existing.color != tag.color) add(FieldNames.COLOR)
                }
            }
            stamp(SyncKind.TAG, tag.id, time, changed)
        }
    }

    fun deleteTag(id: String) {
        write {
            val time = now()
            dao.softDeleteTag(id, time)
            stamp(SyncKind.TAG, id, time, listOf(FieldNames.DELETED_AT))
        }
    }

    // --- FOLDERS ---

    fun getFolderById(id: String): ProjectFolder? = _folders.value.find { it.id == id }

    fun saveFolder(folder: ProjectFolder) {
        write {
            val time = now()
            val existing = getFolderById(folder.id)
            dao.insertFolder(folder.toEntity(updatedAt = time))
            val changed = if (existing == null) {
                FieldNames.FOLDER_ALL
            } else {
                buildList {
                    if (existing.name != folder.name) add(FieldNames.NAME)
                    if (existing.description != folder.description) add(FieldNames.DESCRIPTION)
                    if (existing.color != folder.color) add(FieldNames.COLOR)
                    if (existing.isPinned != folder.isPinned) add(FieldNames.IS_PINNED)
                    if (existing.budgetHours != folder.budgetHours) add(FieldNames.BUDGET_HOURS)
                    if (existing.deadlineDay != folder.deadlineDay) add(FieldNames.DEADLINE)
                    if (existing.isArchived != folder.isArchived) add(FieldNames.ARCHIVED)
                }
            }
            stamp(SyncKind.FOLDER, folder.id, time, changed)
        }
    }

    fun deleteFolder(id: String) {
        write {
            val time = now()
            dao.softDeleteFolder(id, time)
            stamp(SyncKind.FOLDER, id, time, listOf(FieldNames.DELETED_AT))
        }
    }

    fun toggleFolderPin(id: String) {
        write {
            val folder = getFolderById(id) ?: return@write
            val time = now()
            dao.updateFolderPin(id, !folder.isPinned, time)
            stamp(SyncKind.FOLDER, id, time, listOf(FieldNames.IS_PINNED))
        }
    }

    /** The sessions that would stay, disconnected, when only [ids] are deleted. Asked before the delete, for its Undo. */
    fun branchesCutBy(ids: Set<String>): List<CutBranch> = _timenotes.value
        .filter { it.parentTimenoteId in ids && it.id !in ids }
        .map { CutBranch(it.id, it.parentTimenoteId.orEmpty(), it.parentWaypointId) }

    /** Takes a delete back: the sessions and the folder leave the trash and their branches are connected again. */
    fun undo(offer: UndoDelete) {
        offer.ids.forEach { restoreTimenote(it) }
        offer.folderId?.let { restoreFolder(it) }
        if (offer.branches.isEmpty()) return
        write {
            val time = now()
            offer.branches.forEach { branch ->
                dao.reconnectTimenote(branch.id, branch.parentId, branch.waypointId, time)
                stamp(SyncKind.NOTE, branch.id, time, listOf(FieldNames.PARENT_ID, FieldNames.PARENT_WAYPOINT_ID))
            }
        }
    }

    // --- TRASH ---

    fun restoreTimenote(id: String) {
        write {
            val time = now()
            dao.restoreTimenote(id, time)
            stamp(SyncKind.NOTE, id, time, listOf(FieldNames.DELETED_AT))
        }
    }

    fun restoreFolder(id: String) {
        write {
            val time = now()
            dao.restoreFolder(id, time)
            stamp(SyncKind.FOLDER, id, time, listOf(FieldNames.DELETED_AT))
        }
    }

    fun hardDeleteTimenote(id: String) { write { permanentlyDelete(SyncKind.NOTE, id) } }
    fun hardDeleteFolder(id: String) { write { permanentlyDelete(SyncKind.FOLDER, id) } }

    fun emptyTrash() {
        write {
            _deletedTimenotes.value.forEach { permanentlyDelete(SyncKind.NOTE, it.id) }
            _deletedFolders.value.forEach { permanentlyDelete(SyncKind.FOLDER, it.id) }
        }
    }

    /**
     * Removes for good what has been in the trash longer than [TRASH_RETENTION_MS]. Reads the database itself, not the
     * lists the screens use (those may not be loaded yet at app start). Only items that are in the trash AND have a
     * known deletion time before the cutoff are touched; nothing else is ever removed here. Goes through the same path as
     * "Empty trash", so the cloud copy is removed too.
     */
    fun purgeOldTrash() {
        write {
            val cutoff = now() - TRASH_RETENTION_MS
            dao.getAllTimenotesOnce()
                .filter { it.isDeleted && it.deletedAt != null && it.deletedAt < cutoff }
                .forEach { permanentlyDelete(SyncKind.NOTE, it.id) }
            dao.getAllFoldersOnce()
                .filter { it.isDeleted && it.deletedAt != null && it.deletedAt < cutoff }
                .forEach { permanentlyDelete(SyncKind.FOLDER, it.id) }
        }
    }

    /**
     * Removes an item for good. The fact that its cloud copy must be removed too is written FIRST, so a
     * crash between the two steps can never leave a deletion that is forgotten (see PendingRemoteDeleteEntity).
     */
    private suspend fun permanentlyDelete(kind: String, id: String) {
        dao.insertPendingRemoteDelete(PendingRemoteDeleteEntity(kind, id, remoteFileId = null, createdAt = now()))
        when (kind) {
            SyncKind.NOTE -> { dao.hardDeleteTimenote(id); dao.deleteConflictsFor(id) }
            SyncKind.FOLDER -> dao.hardDeleteFolder(id)
        }
        dao.deleteFieldVersions(kind, id)
    }

    // --- OTHER VERSIONS OF A NOTE'S TEXT (see sync/SyncApplier.kt) ---

    /** Texts that lost a merge between devices, newest first. Empty for almost everybody. */
    val textConflicts: StateFlow<List<TextConflict>> = _textConflicts.asStateFlow()

    fun conflictsFor(noteId: String): List<TextConflict> = _textConflicts.value.filter { it.noteId == noteId }

    /**
     * Brings an "other version" back as the note's text. The text that is replaced is kept as an other version in its
     * place, so switching back and forth never loses anything.
     */
    fun restoreTextConflict(noteId: String, textHash: String) {
        write {
            val conflict = dao.getConflictsFor(noteId).find { it.textHash == textHash } ?: return@write
            val note = getTimenoteById(noteId) ?: return@write
            val time = now()
            if (note.description.isNotBlank() && note.description != conflict.text) {
                dao.insertConflict(
                    NoteConflictEntity(noteId, contentHash(note.description), note.description, time, deviceIdSource.deviceId(), time)
                )
            }
            dao.deleteConflict(noteId, textHash)
            dao.updateTimenoteDescription(noteId, conflict.text, time)
            stamp(SyncKind.NOTE, noteId, time, listOf(FieldNames.DESCRIPTION))
        }
    }

    /** The user does not want this other version any more. */
    fun dismissTextConflict(noteId: String, textHash: String) {
        write { dao.deleteConflict(noteId, textHash) }
    }
}

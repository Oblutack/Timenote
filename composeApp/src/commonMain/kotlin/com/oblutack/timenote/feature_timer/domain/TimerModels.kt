package com.oblutack.timenote.feature_timer.domain

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.core.ColorSerializer
import kotlinx.serialization.Serializable

@Serializable
enum class EventType { START, PAUSE, RESUME, END, NOTE }

/**
 * A quick label on a note: what kind of thought it is. Stored by name on the event (inside the session's JSON), so no
 * database change is needed, and older versions of the app simply do not show it.
 */
@Serializable
enum class NoteLabel(val displayName: String) {
    IDEA("Idea"), BLOCKER("Blocker"), DONE("Done"), QUESTION("Question")
}

@Serializable
data class TimelineEvent(
    val id: String,
    val title: String,
    val timestamp: String,
    val type: EventType,
    val isLastItem: Boolean = false,

    // We tell it to use our custom translator for the Color!
    @Serializable(with = ColorSerializer::class) val color: Color? = null,
    val audioPath: String? = null,
    /** An optional quick label (Idea, Blocker, Done, Question); separate from the colour. */
    val label: NoteLabel? = null,
    /** Starred as a key moment (I12). Synced as a set of its own, so it can change after the session ended. */
    val highlighted: Boolean = false
)

/** The note that says where a branch came from: part of the structure, not something to edit. */
private const val BRANCH_NOTE_PREFIX = "Branched from:"

/** A typed note can be edited while the session runs. Voice memos, the branch note and the clock's entries cannot. */
fun TimelineEvent.canEditWhileRunning(): Boolean =
    type == EventType.NOTE && audioPath == null && !title.startsWith(BRANCH_NOTE_PREFIX)

/** Notes and voice memos can be deleted while the session runs; start, pause, resume and end come from the clock. */
fun TimelineEvent.canDeleteWhileRunning(): Boolean =
    type == EventType.NOTE && !title.startsWith(BRANCH_NOTE_PREFIX)

/** A waypoint that was deleted, with where it sat (how many entries were older than it, itself not counted), so Undo puts it back in place. */
data class DeletedWaypoint(val event: TimelineEvent, val olderCount: Int)

@Serializable
data class ActiveSessionBackup(
    val sessionTitle: String,
    val startTimeMillis: Long,
    val totalPauseMillis: Long,
    val lastPauseStartTimeMillis: Long?, // If not null, it means the app was swiped away WHILE paused!
    val isPaused: Boolean,
    val timelineEvents: List<TimelineEvent>,
    val selectedFolderId: String?,
    val selectedCategoryIds: List<String>,
    val parentTimenoteId: String? = null,
    val parentWaypointId: String? = null,
    val continuesTimenoteId: String? = null,
    /** What the session starts with as its description (the open items of the session it continues). */
    val description: String = "",
    val intention: String = "",
    /** The focus block chosen for the session, in minutes; null when there is none. */
    val targetMinutes: Int? = null,
    /** How energetic the person said they felt at the start (1 to 5), if they said. */
    val energy: Int? = null
)


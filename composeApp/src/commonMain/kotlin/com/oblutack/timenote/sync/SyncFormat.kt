package com.oblutack.timenote.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * The language-neutral format of the files stored in the cloud (see docs/cloud-sync-plan.md, section 5).
 * Other platforms (iOS, a web app) read and write exactly this, so keep it independent of Room and Compose:
 * times are epoch milliseconds in UTC, colours are "#RRGGBB", audio is referenced by file name.
 *
 * Every file carries its format version [v]. A file with a higher version than [SYNC_FORMAT_VERSION] must be
 * skipped, never rewritten, so an older app cannot damage data written by a newer one.
 */
const val SYNC_FORMAT_VERSION = 1

val SyncJson = Json {
    ignoreUnknownKeys = true   // newer fields written by newer apps are ignored, not fatal
    encodeDefaults = true
    explicitNulls = true       // "value": null is written out, so other platforms see the field exists
    prettyPrint = false
}

/** A single value together with when ([t], epoch millis) and by which device ([d]) it was last written. */
@Serializable
data class SyncField<T>(val value: T, val t: Long, val d: String)

/** One element of a set (a tag on a note, a voice memo on a note): present or removed, with when and by whom. */
@Serializable
data class SyncSetEntry(val present: Boolean, val t: Long, val d: String)

@Serializable
data class SyncEvent(
    val id: String,
    val title: String,
    val type: String,                 // START, PAUSE, RESUME, END, NOTE
    val offsetSeconds: Int,           // seconds since the session started
    val color: String? = null,        // "#RRGGBB"
    val audio: String? = null,        // voice memo file name
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val label: String? = null         // quick label (NoteLabel name); only written when set, older apps ignore it
)

/**
 * A session's times after the person corrected them (the end moved, a forgotten timer trimmed, a session split): the end of
 * the session and its recorded timeline. It is versioned like every field, and when present it replaces the originally
 * recorded session; the recording itself is never rewritten.
 */
@Serializable
data class SyncTiming(
    val createdAt: Long,
    val session: SyncSession
)

/** The recorded session. Immutable once the session has ended, apart from a [SyncTiming] correction. */
@Serializable
data class SyncSession(
    val activeSeconds: Int,
    val pauseSeconds: Int,
    val events: List<SyncEvent>
)

@Serializable
data class SyncNoteFields(
    val title: SyncField<String>,
    val description: SyncField<String>,
    val folderId: SyncField<String?>,
    val isPinned: SyncField<Boolean>,
    val deletedAt: SyncField<Long?>,
    val parentId: SyncField<String?>,
    val parentWaypointId: SyncField<String?>,
    /** The session this one continues. Files written before this existed have none: read as "not set, older than any edit". */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val continuesId: SyncField<String?> = SyncField(null, 0L, ""),
    /** What the session set out to do, how it turned out (YES, PARTLY, NO), the rating and the reflection. Unset in older files. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val intention: SyncField<String?> = SyncField(null, 0L, ""),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val intentionOutcome: SyncField<String?> = SyncField(null, 0L, ""),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val rating: SyncField<Int?> = SyncField(null, 0L, ""),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val reflection: SyncField<String?> = SyncField(null, 0L, ""),
    /** How energetic the person felt at the start (1 to 5). Unset in older files. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val energy: SyncField<Int?> = SyncField(null, 0L, ""),
    /** The corrected times, when the person changed them. Unset (and not written) for a session that was never corrected. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val timing: SyncField<SyncTiming?> = SyncField(null, 0L, "")
)

@Serializable
data class SyncNote(
    val v: Int = SYNC_FORMAT_VERSION,
    val id: String,
    val createdAt: Long,
    val fields: SyncNoteFields,
    val tags: Map<String, SyncSetEntry>,         // tag id -> membership
    val voiceNotes: Map<String, SyncSetEntry>,   // file name -> membership
    /** Starred waypoints: event id -> starred or not. Only written when there is one, so older files stay as they were. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val highlights: Map<String, SyncSetEntry> = emptyMap(),
    val session: SyncSession
)

@Serializable
data class SyncFolderFields(
    val name: SyncField<String>,
    val description: SyncField<String?>,
    val color: SyncField<String>,
    val isPinned: SyncField<Boolean>,
    val deletedAt: SyncField<Long?>,
    /** Project settings; unset in older files. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val budgetHours: SyncField<Int?> = SyncField(null, 0L, ""),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val deadline: SyncField<Int?> = SyncField(null, 0L, ""),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val archived: SyncField<Boolean> = SyncField(false, 0L, ""),
)

@Serializable
data class SyncFolder(
    val v: Int = SYNC_FORMAT_VERSION,
    val id: String,
    val createdAt: Long,
    val fields: SyncFolderFields
)

@Serializable
data class SyncTagFields(
    val name: SyncField<String>,
    val description: SyncField<String?>,
    val color: SyncField<String>,
    val deletedAt: SyncField<Long?>
)

@Serializable
data class SyncTag(
    val v: Int = SYNC_FORMAT_VERSION,
    val id: String,
    val fields: SyncTagFields
)

/** The format version declared by a file, or null if the text is not a JSON object with a numeric "v". */
fun peekFormatVersion(json: String): Int? = runCatching {
    (SyncJson.parseToJsonElement(json) as JsonObject)["v"]?.jsonPrimitive?.int
}.getOrNull()

/** True if this app understands files of that version. Newer files must be skipped, not rewritten. */
fun isSupportedFormat(version: Int?): Boolean = version != null && version in 1..SYNC_FORMAT_VERSION

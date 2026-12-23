package com.oblutack.timenote.data.database

import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_history.domain.ProjectFolder

// 1. Translates a Timenote into a Database Entity (Turns lists into JSON Strings)
fun Timenote.toEntity(updatedAt: Long): TimenoteEntity {
    return TimenoteEntity(
        id = this.id,
        folderId = this.folderId,
        title = this.title,
        description = this.description,
        audioPath = this.audioPath,
        voiceNotesJson = Json.encodeToString(this.voiceNotes),
        duration = this.duration,
        activeSeconds = this.activeSeconds, // <--- NEW
        pauseSeconds = this.pauseSeconds,   // <--- NEW
        createdAt = this.createdAt,         // <--- NEW
        tagsJson = Json.encodeToString(this.tags),
        timelineEventsJson = Json.encodeToString(this.timelineEvents),
        parentTimenoteId = this.parentTimenoteId,
        parentWaypointId = this.parentWaypointId,
        isPinned = this.isPinned,
        isDeleted = this.isDeleted,
        deletedAt = this.deletedAt,
        updatedAt = updatedAt,
        continuesTimenoteId = this.continuesId
    )
}

fun TimenoteEntity.toDomain(): Timenote {
    return Timenote(
        id = this.id,
        folderId = this.folderId,
        title = this.title,
        description = this.description,
        audioPath = this.audioPath,
        // up to 1.1.0 every memo of a session had the same file name, so a session can hold that name more than once
        voiceNotes = Json.decodeFromString<List<String>>(this.voiceNotesJson).distinct(),
        duration = this.duration,
        activeSeconds = this.activeSeconds, // <--- NEW
        pauseSeconds = this.pauseSeconds,   // <--- NEW
        createdAt = this.createdAt,         // <--- NEW
        tags = Json.decodeFromString<List<TimenoteFolder>>(this.tagsJson),
        parentTimenoteId = this.parentTimenoteId,
        parentWaypointId = this.parentWaypointId,
        isPinned = this.isPinned,
        timelineEvents = Json.decodeFromString<List<TimelineEvent>>(this.timelineEventsJson),
        deletedAt = this.deletedAt,
        continuesId = this.continuesTimenoteId
    )
}

// Folders
fun ProjectFolder.toEntity(updatedAt: Long): FolderEntity {
    return FolderEntity(
        id = this.id,
        name = this.name,
        colorLong = this.color.value.toLong(),
        createdAt = this.createdAt,
        isDeleted = this.isDeleted,
        isPinned = this.isPinned,
        description = this.description,
        deletedAt = this.deletedAt,
        updatedAt = updatedAt,
        isArchived = isArchived
    )
}

fun FolderEntity.toDomain(): ProjectFolder {
    return ProjectFolder(
        id = this.id,
        name = this.name,
        description = this.description,
        color = Color(this.colorLong.toULong()),
        isPinned = this.isPinned,
        createdAt = this.createdAt,
        deletedAt = this.deletedAt,
        isArchived = isArchived
    )
}
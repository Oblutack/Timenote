package com.oblutack.timenote.data.database

import com.oblutack.timenote.feature_history.domain.IntentionOutcome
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
        parentTimenoteId = this.parentTimenoteId, // <-- ADD THIS
        parentWaypointId = this.parentWaypointId,
        isPinned = this.isPinned,
        isDeleted = this.isDeleted,
        deletedAt = this.deletedAt,
        updatedAt = updatedAt,
        continuesTimenoteId = this.continuesId,
        intention = this.intention,
        intentionOutcome = this.intentionOutcome?.name,
        rating = this.rating,
        reflection = this.reflection,
        energy = this.energy
    )
}

fun TimenoteEntity.toDomain(): Timenote {
    return Timenote(
        id = this.id,
        folderId = this.folderId,
        title = this.title,
        description = this.description,
        audioPath = this.audioPath,
        voiceNotes = Json.decodeFromString<List<String>>(this.voiceNotesJson),
        duration = this.duration,
        activeSeconds = this.activeSeconds, // <--- NEW
        pauseSeconds = this.pauseSeconds,   // <--- NEW
        createdAt = this.createdAt,         // <--- NEW
        tags = Json.decodeFromString<List<TimenoteFolder>>(this.tagsJson),
        parentTimenoteId = this.parentTimenoteId, // <-- ADD THIS
        parentWaypointId = this.parentWaypointId,
        isPinned = this.isPinned,
        timelineEvents = Json.decodeFromString<List<TimelineEvent>>(this.timelineEventsJson),
        deletedAt = this.deletedAt,
        continuesId = this.continuesTimenoteId,
        intention = this.intention,
        intentionOutcome = this.intentionOutcome?.let { name -> IntentionOutcome.entries.firstOrNull { it.name == name } },
        rating = this.rating,
        reflection = this.reflection,
        energy = this.energy
    )
}

// --- NEW: Folder Mappers ---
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
        budgetHours = budgetHours,
        deadlineDay = deadlineDay,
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
        budgetHours = budgetHours,
        deadlineDay = deadlineDay,
        isArchived = isArchived
    )
}
package com.oblutack.timenote.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "project_folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val colorLong: Long,
    val createdAt: Long,
    val isPinned: Boolean,
    val isDeleted: Boolean,
    val deletedAt: Long? = null,
    val updatedAt: Long = 0L,
    /** Project settings: time budget in hours, deadline as a day number (epoch days), archived. */
    val budgetHours: Int? = null,
    val deadlineDay: Int? = null,
    val isArchived: Boolean = false
)
package com.oblutack.timenote.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A session template (kept on this device only): what a session starts with. */
@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val title: String,
    val folderId: String?,
    /** The tag ids as a JSON list. */
    val tagIdsJson: String,
    val focusMinutes: Int?,
    val checklist: String,
    val createdAt: Long
)

@Dao
interface TemplateDao {
    @Query("SELECT * FROM templates ORDER BY createdAt ASC")
    fun observeTemplates(): Flow<List<TemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: TemplateEntity)

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun delete(id: String)
}

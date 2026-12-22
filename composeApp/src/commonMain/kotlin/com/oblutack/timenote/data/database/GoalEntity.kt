package com.oblutack.timenote.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A time goal (kept on this device only): what it counts, per day or per week, and how many minutes. */
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String,
    /** ALL, FOLDER or TAG */
    val kind: String,
    /** The folder or tag id; null for ALL */
    val targetId: String?,
    /** DAILY or WEEKLY */
    val period: String,
    val targetMinutes: Int,
    val createdAt: Long
)

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY createdAt ASC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: String)
}

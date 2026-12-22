package com.oblutack.timenote.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** The page of one day. */
@Entity(tableName = "day_pages")
data class DayPageEntity(
    /** Days since 1970-01-01 */
    @PrimaryKey val day: Int,
    val note: String,
    val planTitle: String?,
    val planFolderId: String?,
    val shutdownAt: Long?
)

@Dao
interface DayPageDao {
    @Query("SELECT * FROM day_pages WHERE day = :day")
    fun observe(day: Int): Flow<DayPageEntity?>

    @Query("SELECT * FROM day_pages WHERE day = :day")
    suspend fun get(day: Int): DayPageEntity?

    @Query("SELECT * FROM day_pages")
    suspend fun getAll(): List<DayPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(page: DayPageEntity)
}

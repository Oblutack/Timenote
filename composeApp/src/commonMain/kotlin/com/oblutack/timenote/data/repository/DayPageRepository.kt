package com.oblutack.timenote.data.repository

import com.oblutack.timenote.data.database.DayPageDao
import com.oblutack.timenote.data.database.DayPageEntity
import com.oblutack.timenote.feature_history.domain.DayPage
import com.oblutack.timenote.feature_history.domain.MAX_DAY_NOTE
import com.oblutack.timenote.feature_history.domain.cleanPlanTitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The pages of the days: a note, tomorrow's plan, the shutdown mark. They are part of the backup file and of the Drive sync. */
class DayPageRepository(private val dao: DayPageDao, private val edits: PersonalEdits = PersonalEdits.Plain) {
    private val lock = Mutex()

    fun page(day: Int): Flow<DayPage> = dao.observe(day).map { it?.toPage() ?: DayPage(day) }

    suspend fun saveNote(day: Int, text: String) = change(day, PersonalKeys.dayNote(day)) { it.copy(note = text.take(MAX_DAY_NOTE)) }

    /** Plans the first session of [day]; a blank title removes the plan. */
    suspend fun savePlan(day: Int, title: String, folderId: String?) = change(day, PersonalKeys.dayPlan(day)) {
        val clean = cleanPlanTitle(title)
        it.copy(planTitle = clean, planFolderId = if (clean == null) null else folderId)
    }

    suspend fun clearPlan(day: Int) = change(day, PersonalKeys.dayPlan(day)) { it.copy(planTitle = null, planFolderId = null) }

    suspend fun markShutdown(day: Int, at: Long?) = change(day, PersonalKeys.dayDone(day)) { it.copy(shutdownAt = at) }

    private suspend fun change(day: Int, key: String, edit: (DayPage) -> DayPage) = lock.withLock {
        edits.edit(key) {
            val next = edit(dao.get(day)?.toPage() ?: DayPage(day))
            dao.upsert(next.toEntity())
        }
    }
}

internal fun DayPageEntity.toPage() = DayPage(day, note, planTitle, planFolderId, shutdownAt)
internal fun DayPage.toEntity() = DayPageEntity(day, note, planTitle, planFolderId, shutdownAt)

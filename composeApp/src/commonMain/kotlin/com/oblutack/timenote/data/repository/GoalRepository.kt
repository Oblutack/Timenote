package com.oblutack.timenote.data.repository

import com.oblutack.timenote.data.database.GoalDao
import com.oblutack.timenote.data.database.GoalEntity
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The person's time goals. They are part of the backup file and of the Drive sync. */
class GoalRepository(private val dao: GoalDao, private val edits: PersonalEdits = PersonalEdits.Plain) {
    val goals: Flow<List<Goal>> = dao.observeGoals().map { list -> list.mapNotNull { it.toGoal() } }

    suspend fun save(goal: Goal) = edits.edit(PersonalKeys.GOAL + goal.id) { dao.upsert(goal.toEntity()) }

    suspend fun delete(id: String) = edits.edit(PersonalKeys.GOAL + id, removed = true) { dao.delete(id) }
}

internal fun GoalEntity.toGoal(): Goal? {
    val kind = GoalKind.entries.firstOrNull { it.name == kind } ?: return null
    val period = GoalPeriod.entries.firstOrNull { it.name == period } ?: return null
    return Goal(id, kind, targetId, period, targetMinutes, createdAt)
}

internal fun Goal.toEntity() = GoalEntity(id, kind.name, targetId, period.name, targetMinutes, createdAt)

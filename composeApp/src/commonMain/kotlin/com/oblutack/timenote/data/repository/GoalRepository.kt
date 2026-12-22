package com.oblutack.timenote.data.repository

import com.oblutack.timenote.data.database.GoalDao
import com.oblutack.timenote.data.database.GoalEntity
import com.oblutack.timenote.feature_insights.domain.Goal
import com.oblutack.timenote.feature_insights.domain.GoalKind
import com.oblutack.timenote.feature_insights.domain.GoalPeriod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The person's time goals. They stay on this device (they are not part of the Drive sync or the backup file). */
class GoalRepository(private val dao: GoalDao) {
    val goals: Flow<List<Goal>> = dao.observeGoals().map { list -> list.mapNotNull { it.toGoal() } }

    suspend fun save(goal: Goal) = dao.upsert(goal.toEntity())

    suspend fun delete(id: String) = dao.delete(id)
}

internal fun GoalEntity.toGoal(): Goal? {
    val kind = GoalKind.entries.firstOrNull { it.name == kind } ?: return null
    val period = GoalPeriod.entries.firstOrNull { it.name == period } ?: return null
    return Goal(id, kind, targetId, period, targetMinutes, createdAt)
}

internal fun Goal.toEntity() = GoalEntity(id, kind.name, targetId, period.name, targetMinutes, createdAt)

package com.oblutack.timenote.data.repository

import com.oblutack.timenote.data.database.TemplateDao
import com.oblutack.timenote.data.database.TemplateEntity
import com.oblutack.timenote.feature_timer.domain.MAX_TEMPLATES
import com.oblutack.timenote.feature_timer.domain.SessionTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The person's session templates. They stay on this device (they are not part of the Drive sync). */
class TemplateRepository(private val dao: TemplateDao) {
    val templates: Flow<List<SessionTemplate>> = dao.observeTemplates().map { list -> list.map { it.toTemplate() } }

    /** Saves a new template or changes one with the same id. A new one is refused (false) when [MAX_TEMPLATES] exist. */
    suspend fun save(template: SessionTemplate): Boolean {
        val existing = dao.observeTemplates().first()
        if (existing.none { it.id == template.id } && existing.size >= MAX_TEMPLATES) return false
        dao.upsert(template.toEntity())
        return true
    }

    suspend fun delete(id: String) = dao.delete(id)
}

internal fun TemplateEntity.toTemplate() = SessionTemplate(
    id = id, name = name, title = title, folderId = folderId,
    tagIds = runCatching { Json.decodeFromString<List<String>>(tagIdsJson) }.getOrDefault(emptyList()),
    focusMinutes = focusMinutes, checklist = checklist, createdAt = createdAt
)

internal fun SessionTemplate.toEntity() = TemplateEntity(
    id = id, name = name, title = title, folderId = folderId, tagIdsJson = Json.encodeToString(tagIds),
    focusMinutes = focusMinutes, checklist = checklist, createdAt = createdAt
)

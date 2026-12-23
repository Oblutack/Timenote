package com.oblutack.timenote.data.repository

import com.oblutack.timenote.core.newId
import com.oblutack.timenote.data.database.InboxDao
import com.oblutack.timenote.data.database.InboxItemEntity
import com.oblutack.timenote.feature_timer.domain.InboxItem
import com.oblutack.timenote.feature_timer.domain.MAX_INBOX_ITEMS
import com.oblutack.timenote.feature_timer.domain.cleanInboxText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The person's Inbox of quick notes. It is part of the backup file and of the Drive sync. */
class InboxRepository(
    private val dao: InboxDao,
    private val edits: PersonalEdits = PersonalEdits.Plain,
    private val now: () -> Long
) {
    /** Newest first. */
    val items: Flow<List<InboxItem>> = dao.observeItems().map { list -> list.map { InboxItem(it.id, it.text, it.createdAt) } }

    /** Adds a note. False when it is empty or the Inbox already holds [MAX_INBOX_ITEMS], or when it could not be stored. */
    suspend fun add(raw: String): Boolean {
        val text = cleanInboxText(raw) ?: return false
        if (dao.observeItems().first().size >= MAX_INBOX_ITEMS) return false
        val item = InboxItemEntity(newId(), text, now())
        return edits.edit(PersonalKeys.INBOX + item.id) { dao.upsert(item) }
    }

    suspend fun delete(id: String) = edits.edit(PersonalKeys.INBOX + id, removed = true) { dao.delete(id) }
}

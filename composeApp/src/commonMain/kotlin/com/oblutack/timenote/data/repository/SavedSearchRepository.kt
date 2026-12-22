package com.oblutack.timenote.data.repository

import com.oblutack.timenote.feature_history.domain.SavedSearch
import kotlinx.coroutines.flow.Flow

/** The smart folders: searches kept under a name. They live in the settings store and travel with backups and sync. */
class SavedSearchRepository(private val settings: SettingsRepository, private val edits: PersonalEdits = PersonalEdits.Plain) {
    val searches: Flow<List<SavedSearch>> = settings.savedSearchesFlow

    suspend fun save(search: SavedSearch) = edits.edit(PersonalKeys.SEARCH + search.id) { settings.saveSearch(search) }

    suspend fun delete(id: String) = edits.edit(PersonalKeys.SEARCH + id, removed = true) { settings.deleteSearch(id) }
}

package com.oblutack.timenote.data.repository

import com.oblutack.timenote.core.DEFAULT_STREAK_MINUTES
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import com.oblutack.timenote.feature_history.domain.HistoryDensity
import com.oblutack.timenote.ui.theme.ThemeMode
import com.oblutack.timenote.feature_welcome.TipIds
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import com.oblutack.timenote.core.logError
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import com.oblutack.timenote.core.newId
import com.oblutack.timenote.core.StreakRules
import com.oblutack.timenote.core.ShownItem
import com.oblutack.timenote.core.MINUTES_PER_DAY
import com.oblutack.timenote.core.ReminderSettings
import com.oblutack.timenote.feature_history.domain.MAX_SAVED_SEARCHES
import com.oblutack.timenote.feature_history.domain.SavedSearch
import com.oblutack.timenote.feature_history.domain.decodeSavedSearches
import com.oblutack.timenote.feature_history.domain.encodeSavedSearches
import com.oblutack.timenote.core.hiddenItemsFromKeys
import com.oblutack.timenote.core.restDaysFromNumbers
import com.oblutack.timenote.sync.SyncCheckpoint
import androidx.datastore.preferences.core.longPreferencesKey
import com.oblutack.timenote.sync.SyncPrefs

/** User preferences plus the running-session backup, stored in a (multiplatform) DataStore. */
class SettingsRepository(private val dataStore: DataStore<Preferences>) : DefaultTagsState, DeviceIdSource, SyncCheckpoint, SyncPrefs {

    // --- KEYS ---
    private val USE_MONOCHROME_NODES = booleanPreferencesKey("use_monochrome_nodes")
    private val ENABLE_BACKGROUND_BLUR = booleanPreferencesKey("enable_background_blur")
    private val ENABLE_HAPTICS = booleanPreferencesKey("enable_haptics")
    private val SESSION_ON_LOCK_SCREEN = booleanPreferencesKey("session_on_lock_screen")
    private val APP_LOCK = booleanPreferencesKey("app_lock")
    private val HIDDEN_ITEMS = stringSetPreferencesKey("hidden_items")
    private val SAVED_SEARCHES = stringPreferencesKey("saved_searches")
    private val REMINDER_STREAK_ON = booleanPreferencesKey("reminder_streak_on")
    private val REMINDER_STREAK_MINUTE = intPreferencesKey("reminder_streak_minute")
    private val REMINDER_WEEKLY_ON = booleanPreferencesKey("reminder_weekly_on")
    private val REMINDER_WEEKLY_MINUTE = intPreferencesKey("reminder_weekly_minute")
    private val REMINDER_SHUTDOWN_ON = booleanPreferencesKey("reminder_shutdown_on")
    private val REMINDER_SHUTDOWN_MINUTE = intPreferencesKey("reminder_shutdown_minute")
    private val REMINDER_NEXT_UP_ON = booleanPreferencesKey("reminder_next_up_on")
    private val REMINDER_NEXT_UP_MINUTE = intPreferencesKey("reminder_next_up_minute")
    private val QUIET_ON = booleanPreferencesKey("quiet_hours_on")
    private val QUIET_START = intPreferencesKey("quiet_hours_start")
    private val QUIET_END = intPreferencesKey("quiet_hours_end")
    private val LAST_REMINDER_DAY = longPreferencesKey("last_reminder_day")
    private val STREAK_MIN_MINUTES = intPreferencesKey("streak_min_minutes")
    private val STREAK_REST_DAYS = stringSetPreferencesKey("streak_rest_days")
    private val SILENCE_DURING_SESSIONS = booleanPreferencesKey("silence_during_sessions")
    private val DND_SET_BY_SESSION = booleanPreferencesKey("dnd_set_by_session")
    private val CUSTOM_COLORS_JSON = stringPreferencesKey("custom_colors_json")

    // The key for our emergency timer backup
    private val ACTIVE_SESSION_BACKUP = stringPreferencesKey("active_session_backup")
    private val DEFAULT_TAGS_SEEDED = booleanPreferencesKey("default_tags_seeded")
    private val DEVICE_ID = stringPreferencesKey("device_id")
    private val VOICE_WIFI_ONLY = booleanPreferencesKey("voice_wifi_only")
    private val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
    private val LAST_SYNC_AT = longPreferencesKey("last_sync_at")
    private val SYNC_PAGE_TOKEN = stringPreferencesKey("sync_page_token")
    private val SYNC_ACCOUNT = stringPreferencesKey("sync_linked_account")
    private val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    private val BACKUP_REMINDER_DISMISSED_AT = longPreferencesKey("backup_reminder_dismissed_at")
    private val BACKUP_REMINDER_NOTIFIED_AT = longPreferencesKey("backup_reminder_notified_at")
    private val THEME_MODE = stringPreferencesKey("theme_mode")
    private val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
    private val HISTORY_DENSITY = stringPreferencesKey("history_density")
    private val GRAPH_VIEW = stringPreferencesKey("graph_view")
    private val WELCOME_SEEN = booleanPreferencesKey("welcome_seen")
    private val SEEN_TIPS = stringPreferencesKey("seen_tips")

    /** Every write goes through here. A full phone must not close the app over a setting: the old value stays then. */
    private suspend fun store(change: suspend (MutablePreferences) -> Unit) {
        try {
            dataStore.edit(change)
        } catch (e: IOException) {
            logError("SettingsRepository", "Could not store a setting", e)
        }
    }

    // --- DEFAULT TAGS (see DefaultTagsState) ---
    override suspend fun isSeeded(): Boolean = dataStore.data
        .catch { emit(emptyPreferences()) }
        .first()[DEFAULT_TAGS_SEEDED] ?: false

    override suspend fun markSeeded() {
        store { it[DEFAULT_TAGS_SEEDED] = true }
    }

    // --- VOICE MEMO UPLOADS: Wi-Fi only (on unless the user turns it off) ---
    override val syncEnabledFlow: Flow<Boolean> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[SYNC_ENABLED] ?: false }

    override suspend fun setSyncEnabled(enabled: Boolean) {
        store { it[SYNC_ENABLED] = enabled }
    }

    override val lastSyncAtFlow: Flow<Long?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[LAST_SYNC_AT] }

    override suspend fun setLastSyncAt(time: Long?) {
        store { if (time == null) it.remove(LAST_SYNC_AT) else it[LAST_SYNC_AT] = time }
    }

    override val voiceWifiOnlyFlow: Flow<Boolean> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[VOICE_WIFI_ONLY] ?: true }

    suspend fun voiceWifiOnly(): Boolean = voiceWifiOnlyFlow.first()

    override suspend fun setVoiceWifiOnly(enabled: Boolean) {
        store { it[VOICE_WIFI_ONLY] = enabled }
    }

    // --- THEME: dark, AMOLED, light or follow the phone; optionally the wallpaper colours ---
    /** Null until the first choice is stored: the app shows the dark theme meanwhile. */
    val themeModeFlow: Flow<ThemeMode?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs -> prefs[THEME_MODE]?.let { ThemeMode.fromKey(it) } }

    suspend fun setThemeMode(mode: ThemeMode) {
        store { it[THEME_MODE] = mode.key }
    }

    /**
     * Decides the theme the first time this version runs: people who already use the app keep the dark look they know, a new
     * installation follows the phone. Never overwrites a choice.
     */
    suspend fun ensureThemeDefault(existingUser: Boolean) {
        store { if (it[THEME_MODE] == null) it[THEME_MODE] = (if (existingUser) ThemeMode.Dark else ThemeMode.System).key }
    }

    val dynamicColorsFlow: Flow<Boolean> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[DYNAMIC_COLORS] ?: false }

    suspend fun setDynamicColors(enabled: Boolean) {
        store { it[DYNAMIC_COLORS] = enabled }
    }

    // --- HISTORY LIST: compact rows (the default) or the large cards ---
    val historyDensityFlow: Flow<HistoryDensity> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { HistoryDensity.fromKey(it[HISTORY_DENSITY]) }

    /** Which view of the graph was used last: Families (the first default) or Map. */
    val graphViewFlow: Flow<com.oblutack.timenote.feature_history.domain.GraphView> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { com.oblutack.timenote.feature_history.domain.GraphView.fromKey(it[GRAPH_VIEW]) }

    suspend fun setGraphView(view: com.oblutack.timenote.feature_history.domain.GraphView) {
        store { it[GRAPH_VIEW] = view.key }
    }

    suspend fun setHistoryDensity(density: HistoryDensity) {
        store { it[HISTORY_DENSITY] = density.key }
    }

    // --- FIRST RUN: the welcome screens and the one-time tips ---
    /** True once the welcome screens were seen (or skipped); null until this version has decided it for this phone. */
    val welcomeSeenFlow: Flow<Boolean?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[WELCOME_SEEN] }

    suspend fun setWelcomeSeen(seen: Boolean) {
        store { it[WELCOME_SEEN] = seen }
    }

    /**
     * Decides the first-run state the first time this version runs. A new installation gets the welcome screens and every tip;
     * people who already use the app skip the welcome and the tips about things that were already in the app. Never overwrites.
     */
    suspend fun ensureWelcomeDefault(existingUser: Boolean) {
        store {
            if (it[WELCOME_SEEN] == null) {
                it[WELCOME_SEEN] = existingUser
                if (existingUser && it[SEEN_TIPS] == null) it[SEEN_TIPS] = TipIds.knownToExistingUsers.joinToString(",")
            }
        }
    }

    /** The tips that were already shown (or no longer apply). Empty until stored. */
    val seenTipsFlow: Flow<Set<String>> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs -> prefs[SEEN_TIPS].orEmpty().split(',').filter { it.isNotBlank() }.toSet() }

    suspend fun markTipSeen(id: String) {
        store { prefs ->
            val seen = prefs[SEEN_TIPS].orEmpty().split(',').filter { it.isNotBlank() }.toSet()
            if (id !in seen) prefs[SEEN_TIPS] = (seen + id).joinToString(",")
        }
    }

    /** "Show tips again" in Help. */
    suspend fun resetTips() {
        store { it[SEEN_TIPS] = "" }
    }

    // --- BACKUP FILE: when one was last exported, and when the reminder was last dismissed ---
    val lastBackupAtFlow: Flow<Long?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[LAST_BACKUP_AT] }

    suspend fun setLastBackupAt(time: Long) {
        store { it[LAST_BACKUP_AT] = time }
    }

    val backupReminderDismissedAtFlow: Flow<Long?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[BACKUP_REMINDER_DISMISSED_AT] }

    suspend fun dismissBackupReminder(time: Long) {
        store { it[BACKUP_REMINDER_DISMISSED_AT] = time }
    }

    /** When the system notification about backing up was last sent (kept apart from the card's "Not now"). */
    val backupReminderNotifiedAtFlow: Flow<Long?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[BACKUP_REMINDER_NOTIFIED_AT] }

    suspend fun markBackupReminderNotified(time: Long) {
        store { it[BACKUP_REMINDER_NOTIFIED_AT] = time }
    }

    // --- SYNC CHECKPOINT (see SyncCheckpoint) ---
    override suspend fun pageToken(): String? = dataStore.data
        .catch { emit(emptyPreferences()) }
        .first()[SYNC_PAGE_TOKEN]

    override suspend fun savePageToken(token: String?) {
        store { if (token == null) it.remove(SYNC_PAGE_TOKEN) else it[SYNC_PAGE_TOKEN] = token }
    }

    override suspend fun linkedAccount(): String? = dataStore.data
        .catch { emit(emptyPreferences()) }
        .first()[SYNC_ACCOUNT]

    override suspend fun saveLinkedAccount(account: String?) {
        store { if (account == null) it.remove(SYNC_ACCOUNT) else it[SYNC_ACCOUNT] = account }
    }

    // --- DEVICE ID (see DeviceIdSource) ---
    override suspend fun deviceId(): String {
        var id = ""
        // One atomic edit, so two callers can never end up with different ids
        store { prefs ->
            id = prefs[DEVICE_ID] ?: newId().also { prefs[DEVICE_ID] = it }
        }
        return id.ifEmpty { newId() } // only when the store could not even be read
    }

    // --- READ PREFERENCES ---
    val enableBackgroundBlurFlow: Flow<Boolean>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[ENABLE_BACKGROUND_BLUR] ?: true }

    val enableHapticsFlow: Flow<Boolean>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[ENABLE_HAPTICS] ?: true }
    /** Show the session title and details on a locked screen (off by default: the lock screen only says a session is running). */
    val showSessionOnLockScreenFlow: Flow<Boolean>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[SESSION_ON_LOCK_SCREEN] ?: false }

    /** Turn Do Not Disturb on while a session runs (off by default; needs the phone's Do Not Disturb access). */
    val silenceDuringSessionsFlow: Flow<Boolean>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[SILENCE_DURING_SESSIONS] ?: false }

    /** True while Do Not Disturb is on because of a session: it must be turned off again when the session ends. */
    val dndSetBySessionFlow: Flow<Boolean>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[DND_SET_BY_SESSION] ?: false }

    val useMonochromeNodesFlow: Flow<Boolean>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[USE_MONOCHROME_NODES] ?: true }

    val customColorsFlow: Flow<List<Long>>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { preferences ->
                val json = preferences[CUSTOM_COLORS_JSON] ?: ""
                if (json.isEmpty()) emptyList() else json.split(",").mapNotNull { it.toLongOrNull() }
            }

    // Flow to read the backup
    val activeSessionBackupFlow: Flow<String?>
        get() = dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[ACTIVE_SESSION_BACKUP] }

    // --- WRITE PREFERENCES ---
    suspend fun setBackgroundBlur(enabled: Boolean) {
        store { it[ENABLE_BACKGROUND_BLUR] = enabled }
    }
    suspend fun setMonochromeNodes(enabled: Boolean) {
        store { it[USE_MONOCHROME_NODES] = enabled }
    }

    suspend fun setHaptics(enabled: Boolean) {
        store { it[ENABLE_HAPTICS] = enabled }
    }

    /** App lock: the app asks for the phone's fingerprint, face or screen lock to open (off by default). */
    val appLockFlow: Flow<Boolean>
        get() = dataStore.data.catch { emit(emptyPreferences()) }.map { it[APP_LOCK] ?: false }

    /** Streak rules: the least work that makes a day count (0 = any session) and the weekdays that never break a streak. */
    val streakRulesFlow: Flow<StreakRules>
        get() = dataStore.data.catch { emit(emptyPreferences()) }.map { prefs ->
            StreakRules(
                minMinutes = prefs[STREAK_MIN_MINUTES] ?: DEFAULT_STREAK_MINUTES,
                restDays = restDaysFromNumbers(prefs[STREAK_REST_DAYS].orEmpty().mapNotNull { it.toIntOrNull() })
            )
        }

    suspend fun setStreakMinMinutes(minutes: Int) { store { it[STREAK_MIN_MINUTES] = minutes } }

    /** Turns one weekday (ISO number, 1 = Monday) into or out of a rest day. */
    suspend fun toggleStreakRestDay(isoDay: Int) {
        store { prefs ->
            val current = prefs[STREAK_REST_DAYS].orEmpty()
            val key = isoDay.toString()
            prefs[STREAK_REST_DAYS] = if (key in current) current - key else current + key
        }
    }

    /** The parts of screens the person hid in Customize (nothing is hidden by default). */
    val hiddenItemsFlow: Flow<Set<ShownItem>>
        get() = dataStore.data.catch { emit(emptyPreferences()) }.map { hiddenItemsFromKeys(it[HIDDEN_ITEMS].orEmpty()) }

    suspend fun setItemShown(item: ShownItem, shown: Boolean) {
        store { prefs ->
            val current = prefs[HIDDEN_ITEMS].orEmpty()
            prefs[HIDDEN_ITEMS] = if (shown) current - item.key else current + item.key
        }
    }

    suspend fun showAllItems() { store { it.remove(HIDDEN_ITEMS) } }

    // --- REMINDERS (all off until switched on) ---
    private fun androidx.datastore.preferences.core.Preferences.reminders(): ReminderSettings {
        val d = ReminderSettings()
        return ReminderSettings(
            streakOn = this[REMINDER_STREAK_ON] ?: d.streakOn,
            streakMinute = (this[REMINDER_STREAK_MINUTE] ?: d.streakMinute).coerceIn(0, MINUTES_PER_DAY - 1),
            weeklyOn = this[REMINDER_WEEKLY_ON] ?: d.weeklyOn,
            weeklyMinute = (this[REMINDER_WEEKLY_MINUTE] ?: d.weeklyMinute).coerceIn(0, MINUTES_PER_DAY - 1),
            shutdownOn = this[REMINDER_SHUTDOWN_ON] ?: d.shutdownOn,
            shutdownMinute = (this[REMINDER_SHUTDOWN_MINUTE] ?: d.shutdownMinute).coerceIn(0, MINUTES_PER_DAY - 1),
            nextUpOn = this[REMINDER_NEXT_UP_ON] ?: d.nextUpOn,
            nextUpMinute = (this[REMINDER_NEXT_UP_MINUTE] ?: d.nextUpMinute).coerceIn(0, MINUTES_PER_DAY - 1),
            quietOn = this[QUIET_ON] ?: d.quietOn,
            quietStartMinute = (this[QUIET_START] ?: d.quietStartMinute).coerceIn(0, MINUTES_PER_DAY - 1),
            quietEndMinute = (this[QUIET_END] ?: d.quietEndMinute).coerceIn(0, MINUTES_PER_DAY - 1)
        )
    }

    val reminderSettingsFlow: Flow<ReminderSettings>
        get() = dataStore.data.catch { emit(emptyPreferences()) }.map { it.reminders() }

    suspend fun updateReminders(change: (ReminderSettings) -> ReminderSettings) {
        store { p ->
            val n = change(p.reminders())
            p[REMINDER_STREAK_ON] = n.streakOn
            p[REMINDER_STREAK_MINUTE] = n.streakMinute.coerceIn(0, MINUTES_PER_DAY - 1)
            p[REMINDER_WEEKLY_ON] = n.weeklyOn
            p[REMINDER_WEEKLY_MINUTE] = n.weeklyMinute.coerceIn(0, MINUTES_PER_DAY - 1)
            p[REMINDER_SHUTDOWN_ON] = n.shutdownOn
            p[REMINDER_SHUTDOWN_MINUTE] = n.shutdownMinute.coerceIn(0, MINUTES_PER_DAY - 1)
            p[REMINDER_NEXT_UP_ON] = n.nextUpOn
            p[REMINDER_NEXT_UP_MINUTE] = n.nextUpMinute.coerceIn(0, MINUTES_PER_DAY - 1)
            p[QUIET_ON] = n.quietOn
            p[QUIET_START] = n.quietStartMinute.coerceIn(0, MINUTES_PER_DAY - 1)
            p[QUIET_END] = n.quietEndMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        }
    }

    /** The day (as days since 1970) a reminder was last sent, so there is at most one a day. */
    val lastReminderDayFlow: Flow<Long?>
        get() = dataStore.data.catch { emit(emptyPreferences()) }.map { it[LAST_REMINDER_DAY] }

    suspend fun setLastReminderDay(day: Long) { store { it[LAST_REMINDER_DAY] = day } }

    // --- SETTINGS IN THE BACKUP FILE ---

    /**
     * What a backup carries: the looks, the streak rules, what is hidden, the times. Left out is what belongs to this phone or needs its
     * permission (reminder switches, Do Not Disturb, app lock) and all bookkeeping.
     */
    private val backupSwitches = listOf(
        USE_MONOCHROME_NODES, ENABLE_BACKGROUND_BLUR, ENABLE_HAPTICS, SESSION_ON_LOCK_SCREEN, QUIET_ON, VOICE_WIFI_ONLY, DYNAMIC_COLORS
    )
    private val backupNumbers = listOf(
        REMINDER_STREAK_MINUTE, REMINDER_WEEKLY_MINUTE, REMINDER_SHUTDOWN_MINUTE, REMINDER_NEXT_UP_MINUTE, QUIET_START, QUIET_END, STREAK_MIN_MINUTES
    )
    private val backupTexts = listOf(CUSTOM_COLORS_JSON, THEME_MODE, HISTORY_DENSITY, GRAPH_VIEW)
    private val backupLists = listOf(HIDDEN_ITEMS, STREAK_REST_DAYS)

    /** The chosen settings as plain JSON; a setting that was never touched is not in it. */
    suspend fun exportSettings(): JsonObject {
        val prefs = dataStore.data.catch { emit(emptyPreferences()) }.first()
        return buildJsonObject {
            backupSwitches.forEach { key -> prefs[key]?.let { put(key.name, JsonPrimitive(it)) } }
            backupNumbers.forEach { key -> prefs[key]?.let { put(key.name, JsonPrimitive(it)) } }
            backupTexts.forEach { key -> prefs[key]?.let { put(key.name, JsonPrimitive(it)) } }
            backupLists.forEach { key -> prefs[key]?.let { list -> put(key.name, JsonArray(list.sorted().map { JsonPrimitive(it) })) } }
        }
    }

    /** Puts the settings of a backup in place. What is unknown or of the wrong kind is left out. */
    suspend fun importSettings(saved: JsonObject) {
        store { prefs ->
            fun one(name: String) = saved[name] as? JsonPrimitive
            backupSwitches.forEach { key -> one(key.name)?.booleanOrNull?.let { prefs[key] = it } }
            backupNumbers.forEach { key -> one(key.name)?.intOrNull?.let { prefs[key] = it } }
            backupTexts.forEach { key -> one(key.name)?.takeIf { it.isString }?.let { prefs[key] = it.content } }
            backupLists.forEach { key -> (saved[key.name] as? JsonArray)?.let { list -> prefs[key] = list.mapNotNull { (it as? JsonPrimitive)?.content }.toSet() } }
        }
    }

    /** Searches kept under a name ("smart folders"); saved and deleted through SavedSearchRepository. */
    val savedSearchesFlow: Flow<List<SavedSearch>>
        get() = dataStore.data.catch { emit(emptyPreferences()) }.map { decodeSavedSearches(it[SAVED_SEARCHES]) }

    /** Adds the search, or replaces the one with the same id; at most [MAX_SAVED_SEARCHES]. */
    suspend fun saveSearch(search: SavedSearch) {
        store { prefs ->
            val current = decodeSavedSearches(prefs[SAVED_SEARCHES])
            val next = if (current.any { it.id == search.id }) current.map { if (it.id == search.id) search else it }
            else if (current.size < MAX_SAVED_SEARCHES) current + search else current
            prefs[SAVED_SEARCHES] = encodeSavedSearches(next)
        }
    }

    /** For backups and sync: adds or replaces, whatever the number (nothing that was saved is dropped). */
    suspend fun putSearch(search: SavedSearch) {
        store { prefs ->
            val current = decodeSavedSearches(prefs[SAVED_SEARCHES])
            prefs[SAVED_SEARCHES] = encodeSavedSearches(
                if (current.any { it.id == search.id }) current.map { if (it.id == search.id) search else it } else current + search
            )
        }
    }

    suspend fun deleteSearch(id: String) {
        store { prefs -> prefs[SAVED_SEARCHES] = encodeSavedSearches(decodeSavedSearches(prefs[SAVED_SEARCHES]).filter { it.id != id }) }
    }

    suspend fun setAppLock(enabled: Boolean) { store { it[APP_LOCK] = enabled } }

    suspend fun setShowSessionOnLockScreen(enabled: Boolean) {
        store { it[SESSION_ON_LOCK_SCREEN] = enabled }
    }

    suspend fun setSilenceDuringSessions(enabled: Boolean) {
        store { it[SILENCE_DURING_SESSIONS] = enabled }
    }

    suspend fun setDndSetBySession(value: Boolean) {
        store { it[DND_SET_BY_SESSION] = value }
    }

    suspend fun addCustomColor(colorLong: Long) {
        store { preferences ->
            val currentListStr = preferences[CUSTOM_COLORS_JSON] ?: ""
            val currentList = if (currentListStr.isEmpty()) mutableListOf() else currentListStr.split(",").toMutableList()

            if (!currentList.contains(colorLong.toString())) {
                currentList.add(colorLong.toString())
                preferences[CUSTOM_COLORS_JSON] = currentList.joinToString(",")
            }
        }
    }

    suspend fun removeCustomColor(colorLong: Long) {
        store { preferences ->
            val currentListStr = preferences[CUSTOM_COLORS_JSON] ?: ""
            val currentList = currentListStr.split(",").toMutableList()
            currentList.remove(colorLong.toString())
            preferences[CUSTOM_COLORS_JSON] = currentList.joinToString(",")
        }
    }

    /** Removes the backup of the session that started at [startMillis], once it is saved. A newer session's backup stays. */
    suspend fun clearActiveSession(startMillis: Long) {
        store { preferences ->
            val stored = preferences[ACTIVE_SESSION_BACKUP] ?: return@store
            val start = try {
                (Json.parseToJsonElement(stored) as? JsonObject)?.get("startTimeMillis")?.jsonPrimitive?.longOrNull
            } catch (e: IllegalArgumentException) { null }
            if (start == null || start == startMillis) preferences.remove(ACTIVE_SESSION_BACKUP)
        }
    }

    // Save or Clear the Backup
    suspend fun saveActiveSession(json: String?) {
        store { preferences ->
            if (json == null) {
                preferences.remove(ACTIVE_SESSION_BACKUP) // Clear it when timer ends
            } else {
                preferences[ACTIVE_SESSION_BACKUP] = json // Save it when ticking
            }
        }
    }
}
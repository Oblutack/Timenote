package com.oblutack.timenote.sync

import com.oblutack.timenote.data.database.DayPageDao
import com.oblutack.timenote.data.database.DayPageEntity
import com.oblutack.timenote.data.database.FieldVersionEntity
import com.oblutack.timenote.data.database.GoalDao
import com.oblutack.timenote.data.database.GoalEntity
import com.oblutack.timenote.data.database.InboxDao
import com.oblutack.timenote.data.database.InboxItemEntity
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.database.TemplateDao
import com.oblutack.timenote.data.database.TemplateEntity
import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.data.repository.DeviceIdSource
import com.oblutack.timenote.data.repository.PersonalKeys
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.data.repository.WriteLock
import com.oblutack.timenote.feature_history.domain.SavedSearch
import com.oblutack.timenote.getCurrentTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SyncGoal(val kind: String, val targetId: String?, val period: String, val targetMinutes: Int, val createdAt: Long)

@Serializable
data class SyncTemplate(
    val name: String, val title: String, val folderId: String?, val tagIds: List<String>,
    val focusMinutes: Int?, val checklist: String, val createdAt: Long
)

@Serializable
data class SyncInboxNote(val text: String, val createdAt: Long)

@Serializable
data class SyncSearch(val name: String, val query: String)

@Serializable
data class SyncPlan(val title: String, val folderId: String?)

/** One day page. Its parts are written apart, so a note on one phone and a plan on another both stay. */
@Serializable
data class SyncDay(
    val note: SyncField<String> = SyncField("", 0L, ""),
    val plan: SyncField<SyncPlan?> = SyncField(null, 0L, ""),
    val shutdownAt: SyncField<Long?> = SyncField(null, 0L, "")
)

/**
 * The person's own extras in one file: goals, templates, Inbox notes, smart folders (by id) and day pages (by day, counted from
 * 1970-01-01). A null value means it was removed.
 */
@Serializable
data class SyncPersonal(
    val v: Int = SYNC_FORMAT_VERSION,
    val goals: Map<String, SyncField<SyncGoal?>> = emptyMap(),
    val templates: Map<String, SyncField<SyncTemplate?>> = emptyMap(),
    val inbox: Map<String, SyncField<SyncInboxNote?>> = emptyMap(),
    val searches: Map<String, SyncField<SyncSearch?>> = emptyMap(),
    val days: Map<String, SyncDay> = emptyMap()
) {
    val isEmpty: Boolean get() = goals.isEmpty() && templates.isEmpty() && inbox.isEmpty() && searches.isEmpty() && days.isEmpty()
}

// ---- merging: each item (and each part of a day) on its own, the newest write wins ----

private fun <V> mergeMaps(a: Map<String, V>, b: Map<String, V>, merge: (V, V) -> V): Map<String, V> =
    (a.keys + b.keys).sorted().associateWith { key ->
        val x = a[key]
        val y = b[key]
        if (x != null && y != null) merge(x, y) else x ?: y!!
    }

fun mergePersonal(a: SyncPersonal, b: SyncPersonal): SyncPersonal = SyncPersonal(
    goals = mergeMaps(a.goals, b.goals, ::newest),
    templates = mergeMaps(a.templates, b.templates, ::newest),
    inbox = mergeMaps(a.inbox, b.inbox, ::newest),
    searches = mergeMaps(a.searches, b.searches, ::newest),
    days = mergeMaps(a.days, b.days) { x, y ->
        SyncDay(newest(x.note, y.note), newest(x.plan, y.plan), newest(x.shutdownAt, y.shutdownAt))
    }
)

private fun <T> SyncField<T>.held(limit: Long) = if (t > limit) copy(t = limit) else this

fun SyncPersonal.clampedTo(limit: Long): SyncPersonal = copy(
    goals = goals.mapValues { it.value.held(limit) },
    templates = templates.mapValues { it.value.held(limit) },
    inbox = inbox.mapValues { it.value.held(limit) },
    searches = searches.mapValues { it.value.held(limit) },
    days = days.mapValues { (_, d) -> SyncDay(d.note.held(limit), d.plan.held(limit), d.shutdownAt.held(limit)) }
)

private const val DAY_MILLIS = 86_400_000L

/** Reads the extras of this device as one [SyncPersonal] and merges one from outside (the cloud, a backup file) into them. */
class PersonalStore(
    private val goals: GoalDao,
    private val templates: TemplateDao,
    private val inbox: InboxDao,
    private val days: DayPageDao,
    private val settings: SettingsRepository,
    private val dao: TimenoteDao,
    private val deviceIdSource: DeviceIdSource,
    private val writeLock: WriteLock,
    private val now: () -> Long = ::getCurrentTimeMillis
) {
    /** What applying did, and to how many items. */
    data class Applied(val outcome: ApplyOutcome, val changedItems: Int)

    /** Everything on this device; null when there is nothing at all. */
    suspend fun snapshot(): SyncPersonal? = writeLock.run { read() }.takeIf { !it.isEmpty }

    suspend fun apply(incoming: SyncPersonal): Applied = writeLock.run {
        val remote = incoming.clampedTo(now() + MAX_CLOCK_SKEW_MS)
        val local = read()
        val merged = mergePersonal(local, remote)
        val equalsRemote = merged == mergePersonal(remote, remote)
        if (merged == local) return@run Applied(ApplyOutcome(ApplyChange.UNCHANGED, equalsRemote), 0)
        val changed = write(local, merged)
        Applied(ApplyOutcome(if (local.isEmpty) ApplyChange.ADDED else ApplyChange.UPDATED, equalsRemote), changed)
    }

    private suspend fun read(): SyncPersonal {
        val device = deviceIdSource.deviceId()
        val stamps = dao.getFieldVersions(SyncKind.PERSONAL, SyncKind.PERSONAL_ID).associateBy { it.field }

        /** The rows under their id, then what was removed here (a stamp without a row). Rows without a stamp count as old as [bornAt]. */
        fun <R, V> items(prefix: String, rows: List<R>, id: (R) -> String, bornAt: (R) -> Long, value: (R) -> V): Map<String, SyncField<V?>> {
            val present = rows.associate { row ->
                val stamp = stamps[prefix + id(row)]
                id(row) to SyncField<V?>(value(row), stamp?.updatedAt ?: bornAt(row), stamp?.deviceId ?: device)
            }
            val removed = stamps.values
                .filter { !it.present && it.field.startsWith(prefix) && it.field.removePrefix(prefix) !in present }
                .associate { it.field.removePrefix(prefix) to SyncField<V?>(null, it.updatedAt, it.deviceId) }
            return (present + removed).sortedByKey()
        }

        fun <T> part(key: String, day: Int, value: T, empty: T): SyncField<T> {
            val stamp = stamps[key]
            return when {
                stamp != null -> SyncField(value, stamp.updatedAt, stamp.deviceId)
                value == empty -> SyncField(empty, 0L, "")
                else -> SyncField(value, day * DAY_MILLIS, device)
            }
        }

        return SyncPersonal(
            goals = items(PersonalKeys.GOAL, goals.observeGoals().first(), { it.id }, { it.createdAt }) {
                SyncGoal(it.kind, it.targetId, it.period, it.targetMinutes, it.createdAt)
            },
            templates = items(PersonalKeys.TEMPLATE, templates.observeTemplates().first(), { it.id }, { it.createdAt }) {
                val tagIds = runCatching { Json.decodeFromString<List<String>>(it.tagIdsJson) }.getOrDefault(emptyList())
                SyncTemplate(it.name, it.title, it.folderId, tagIds, it.focusMinutes, it.checklist, it.createdAt)
            },
            inbox = items(PersonalKeys.INBOX, inbox.observeItems().first(), { it.id }, { it.createdAt }) { SyncInboxNote(it.text, it.createdAt) },
            searches = items(PersonalKeys.SEARCH, settings.savedSearchesFlow.first(), { it.id }, { 1L }) { SyncSearch(it.name, it.query) },
            days = days.getAll().associate { row ->
                row.day.toString() to SyncDay(
                    note = part(PersonalKeys.dayNote(row.day), row.day, row.note, ""),
                    plan = part(PersonalKeys.dayPlan(row.day), row.day, row.planTitle?.let { SyncPlan(it, row.planFolderId) }, null),
                    shutdownAt = part(PersonalKeys.dayDone(row.day), row.day, row.shutdownAt, null)
                )
            }.sortedByKey()
        )
    }

    /** Writes only what differs. Returns the number of items (a day counts once). */
    private suspend fun write(before: SyncPersonal, after: SyncPersonal): Int {
        var changed = 0
        suspend fun stamp(key: String, field: SyncField<*>, present: Boolean = field.value != null) =
            dao.upsertFieldVersion(FieldVersionEntity(SyncKind.PERSONAL, SyncKind.PERSONAL_ID, key, field.t, field.d, present))

        suspend fun <V> items(prefix: String, old: Map<String, SyncField<V?>>, new: Map<String, SyncField<V?>>, save: suspend (String, V) -> Unit, remove: suspend (String) -> Unit) {
            for ((id, field) in new) {
                val was = old[id]
                if (was == field) continue
                val value = field.value
                if (value != was?.value) {
                    if (value == null) remove(id) else save(id, value)
                    changed++
                }
                stamp(prefix + id, field)
            }
        }

        items(PersonalKeys.GOAL, before.goals, after.goals, { id, g ->
            goals.upsert(GoalEntity(id, g.kind, g.targetId, g.period, g.targetMinutes, g.createdAt))
        }, { goals.delete(it) })
        items(PersonalKeys.TEMPLATE, before.templates, after.templates, { id, t ->
            templates.upsert(TemplateEntity(id, t.name, t.title, t.folderId, Json.encodeToString(t.tagIds), t.focusMinutes, t.checklist, t.createdAt))
        }, { templates.delete(it) })
        items(PersonalKeys.INBOX, before.inbox, after.inbox, { id, n -> inbox.upsert(InboxItemEntity(id, n.text, n.createdAt)) }, { inbox.delete(it) })
        items(PersonalKeys.SEARCH, before.searches, after.searches, { id, s ->
            settings.putSearch(SavedSearch(id, s.name, s.query))
        }, { settings.deleteSearch(it) })

        for ((key, day) in after.days) {
            val was = before.days[key]
            val number = key.toIntOrNull() ?: continue
            if (was == day) continue
            days.upsert(DayPageEntity(number, day.note.value, day.plan.value?.title, day.plan.value?.folderId, day.shutdownAt.value))
            if (day.note != was?.note && day.note.t > 0) stamp(PersonalKeys.dayNote(number), day.note, present = true)
            if (day.plan != was?.plan && day.plan.t > 0) stamp(PersonalKeys.dayPlan(number), day.plan, present = true)
            if (day.shutdownAt != was?.shutdownAt && day.shutdownAt.t > 0) stamp(PersonalKeys.dayDone(number), day.shutdownAt, present = true)
            changed++
        }
        return changed
    }

    private fun <V> Map<String, V>.sortedByKey(): Map<String, V> = keys.sorted().associateWith { getValue(it) }
}

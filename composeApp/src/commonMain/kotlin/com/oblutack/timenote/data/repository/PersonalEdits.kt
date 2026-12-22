package com.oblutack.timenote.data.repository

import com.oblutack.timenote.data.database.FieldVersionEntity
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.getCurrentTimeMillis

/**
 * Around every change to the person's own extras (goals, templates, Inbox, day pages, smart folders): what changed is noted with
 * when and on which device, in the same table as every other edit, so backups and sync can merge them.
 * The key names the item, see [PersonalKeys].
 */
interface PersonalEdits {
    suspend fun <T> edit(key: String, removed: Boolean = false, change: suspend () -> T): T

    /** Only makes the change. For previews and tests that do not look at sync. */
    object Plain : PersonalEdits {
        override suspend fun <T> edit(key: String, removed: Boolean, change: suspend () -> T): T = change()
    }
}

/** Names of the extras in field_versions (kind [SyncKind.PERSONAL]). */
object PersonalKeys {
    const val GOAL = "goal:"
    const val TEMPLATE = "template:"
    const val INBOX = "inbox:"
    const val SEARCH = "search:"
    const val DAY = "day:"
    fun dayNote(day: Int) = "$DAY$day:note"
    fun dayPlan(day: Int) = "$DAY$day:plan"
    fun dayDone(day: Int) = "$DAY$day:done"
}

class StampedPersonalEdits(
    private val dao: TimenoteDao,
    private val deviceIdSource: DeviceIdSource,
    private val writeLock: WriteLock,
    private val now: () -> Long = ::getCurrentTimeMillis,
    /** Tells sync that there is something new to send. */
    private val onEdited: () -> Unit = {}
) : PersonalEdits {
    override suspend fun <T> edit(key: String, removed: Boolean, change: suspend () -> T): T {
        val device = deviceIdSource.deviceId()
        val result = writeLock.run {
            val done = change()
            dao.upsertFieldVersion(FieldVersionEntity(SyncKind.PERSONAL, SyncKind.PERSONAL_ID, key, now(), device, present = !removed))
            done
        }
        onEdited()
        return result
    }
}

package com.oblutack.timenote.data.repository

import com.oblutack.timenote.data.database.FieldVersionEntity
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.getCurrentTimeMillis
import kotlinx.coroutines.CancellationException

/**
 * Around every change to the person's own extras (goals, templates, Inbox, day pages, smart folders): what changed is noted with
 * when and on which device, in the same table as every other edit, so backups and sync can merge them.
 * The key names the item, see [PersonalKeys].
 */
interface PersonalEdits {
    /** False when the change could not be stored (the phone's storage is full). */
    suspend fun edit(key: String, removed: Boolean = false, change: suspend () -> Unit): Boolean

    /** Only makes the change. For previews and tests that do not look at sync. */
    object Plain : PersonalEdits {
        override suspend fun edit(key: String, removed: Boolean, change: suspend () -> Unit): Boolean {
            change()
            return true
        }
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
    private val onEdited: () -> Unit = {},
    /** Tells the app that a change could not be stored. */
    private val onFailed: () -> Unit = {}
) : PersonalEdits {
    override suspend fun edit(key: String, removed: Boolean, change: suspend () -> Unit): Boolean {
        val device = deviceIdSource.deviceId()
        try {
            writeLock.run {
                change()
                dao.upsertFieldVersion(FieldVersionEntity(SyncKind.PERSONAL, SyncKind.PERSONAL_ID, key, now(), device, present = !removed))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("PersonalEdits", "Could not store a change", e)
            onFailed()
            return false
        }
        onEdited()
        return true
    }
}

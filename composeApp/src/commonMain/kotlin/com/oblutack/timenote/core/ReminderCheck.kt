package com.oblutack.timenote.core

import com.oblutack.timenote.data.database.TimenoteDao
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.feature_history.domain.shutdownReminderText
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Decides, when a reminder comes due, whether to say anything: it must still be switched on, not too late, outside the quiet
 * hours, the only one today, and true (a streak really at risk, a week with sessions in it).
 */
class ReminderCheck(
    private val dao: TimenoteDao,
    private val settings: SettingsRepository,
    private val dayPages: com.oblutack.timenote.data.repository.DayPageRepository? = null
) {
    suspend fun textIfDue(kind: ReminderKind, plannedAt: Long, now: Long, zone: TimeZone): String? {
        val s = settings.reminderSettingsFlow.first()
        val on = when (kind) {
            ReminderKind.STREAK -> s.streakOn; ReminderKind.WEEKLY -> s.weeklyOn; ReminderKind.SHUTDOWN -> s.shutdownOn; ReminderKind.NEXT_UP -> s.nextUpOn
        }
        if (!on || now - plannedAt > REMINDER_MAX_LATE_MILLIS) return null
        val local = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
        if (inQuietHours(local.hour * 60 + local.minute, s)) return null
        // "Next up" is something the person planned themselves: it is not held back by another reminder today, and does not hold the others back
        if (kind != ReminderKind.NEXT_UP && settings.lastReminderDayFlow.first() == local.date.toEpochDays().toLong()) return null

        // Someone in the middle of a session does not need to be told to start one
        if ((kind == ReminderKind.STREAK || kind == ReminderKind.NEXT_UP) && settings.activeSessionBackupFlow.first() != null) return null

        val notes = dao.getAllTimenotesOnce().filter { !it.isDeleted && it.createdAt > 0 }
        return when (kind) {
            ReminderKind.NEXT_UP -> {
                val day = local.date.toEpochDays().toInt()
                val worked = notes.any { Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(zone).date == local.date }
                nextUpReminderText(dayPages?.page(day)?.first()?.planTitle, worked)
            }
            ReminderKind.STREAK -> {
                val perDay = notes.groupBy { Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(zone).date }
                    .mapValues { (_, day) -> day.sumOf { it.activeSeconds } }
                streakReminderText(perDay, settings.streakRulesFlow.first(), local.date)
            }
            ReminderKind.WEEKLY -> weeklyReminderText(notes.map { WorkedSpan(it.createdAt, it.activeSeconds) }, local.date, zone)
            ReminderKind.SHUTDOWN -> {
                val today = notes.filter { Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(zone).date == local.date }
                val open = today.sumOf { n -> n.description.lineSequence().count { line -> line.trimStart().let { t -> t.startsWith("- [ ]") || t.startsWith("* [ ]") || t.startsWith("+ [ ]") } } }
                shutdownReminderText(open, today.sumOf { it.activeSeconds })
            }
        }
    }

    /** One reminder a day: after one was sent, the others wait for tomorrow. */
    suspend fun markSent(now: Long, zone: TimeZone) =
        settings.setLastReminderDay(Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date.toEpochDays().toLong())
}

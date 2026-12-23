package com.oblutack.timenote

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.oblutack.timenote.backup.EXTRA_OPEN_ROUTE
import com.oblutack.timenote.core.ReminderKind
import com.oblutack.timenote.core.ReminderSettings
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.nextReminder
import com.oblutack.timenote.core.startPlanRoute
import kotlinx.datetime.Instant
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "reminders"
private const val NOTIFICATION_ID = 4201
/** The reminders that ask to start: gone once a session runs. */
private const val START_NOTIFICATION_ID = 4202
private const val WORK_NAME = "timenote-reminder"
private const val KEY_KIND = "kind"
private const val KEY_AT = "at"
private const val KEY_SLOT = "slot"

/**
 * One chain of work, one link at a time: the work waits until the next reminder is due, runs, and queues the next one.
 * The two slots alternate so a link can queue the next without replacing itself.
 */
object ReminderScheduler {
    /** Settings changed: forget the chain and start it again from the settings. */
    fun reschedule(context: Context, settings: ReminderSettings) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork("$WORK_NAME-0")
        work.cancelUniqueWork("$WORK_NAME-1")
        enqueueNext(context, settings, slot = 0)
    }

    /**
     * The app's process started. That may be because a reminder is due right now: WorkManager starts the process to run it, so the
     * chain must not be cancelled here. It is only started when nothing is waiting or running.
     */
    suspend fun ensure(context: Context, settings: ReminderSettings) {
        val waiting = withContext(Dispatchers.IO) {
            listOf(0, 1).any { slot ->
                WorkManager.getInstance(context).getWorkInfosForUniqueWork("$WORK_NAME-$slot").get().any { !it.state.isFinished }
            }
        }
        if (!waiting) enqueueNext(context, settings, slot = 0)
    }

    /** A session started: "Next up" and "Keep your streak" have done their job. */
    fun clearStartReminders(context: Context) = NotificationManagerCompat.from(context).cancel(START_NOTIFICATION_ID)

    internal fun enqueueNext(context: Context, settings: ReminderSettings, slot: Int) {
        val now = System.currentTimeMillis()
        val next = nextReminder(settings, now, TimeZone.currentSystemDefault()) ?: return
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay((next.atMillis - now).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_KIND to next.kind.name, KEY_AT to next.atMillis, KEY_SLOT to slot))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("$WORK_NAME-$slot", ExistingWorkPolicy.REPLACE, request)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TimenoteApplication ?: return Result.success()
        val container = app.container
        val slot = inputData.getInt(KEY_SLOT, 0)
        try {
            val kind = runCatching { ReminderKind.valueOf(inputData.getString(KEY_KIND).orEmpty()) }.getOrNull()
            val check = container.reminderCheck
            if (kind != null && check != null) {
                val now = System.currentTimeMillis()
                val zone = TimeZone.currentSystemDefault()
                val text = check.textIfDue(kind, inputData.getLong(KEY_AT, now), now, zone)
                if (text != null && canNotify()) {
                    show(kind, text, now, zone)
                    if (kind != ReminderKind.NEXT_UP) check.markSent(now, zone) // "Next up" does not use up the day's one reminder
                }
            }
        } catch (e: Exception) {
            logError("Reminder", "Reminder check failed", e)
        } finally {
            // Whatever happened, the next reminder is queued (the other slot, so this link is not replaced)
            runCatching {
                val settings = container.settingsRepository.reminderSettingsFlow.first()
                ReminderScheduler.enqueueNext(applicationContext, settings, 1 - slot)
            }
        }
        return Result.success()
    }

    private fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
    }

    private fun show(kind: ReminderKind, text: String, now: Long, zone: TimeZone) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Its own channel, so all reminders can be muted in the system settings without touching the timer notification
            val channel = NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val (title, route) = when (kind) {
            ReminderKind.STREAK -> "Keep your streak" to "timer"
            ReminderKind.WEEKLY -> "Your weekly review" to "insights"
            ReminderKind.SHUTDOWN -> "Wrap up your day" to "day"
            ReminderKind.NEXT_UP -> "Next up" to "timer"
        }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_ROUTE, route)
        }
        val pending = PendingIntent.getActivity(context, OpenCodes.REMINDER + kind.ordinal, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (kind == ReminderKind.NEXT_UP) {
            // Start opens the app on the timer and starts the planned session (a running one is left alone)
            val day = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date.toEpochDays().toInt()
            val start = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ROUTE, startPlanRoute(day))
            }
            builder.addAction(0, "Start", PendingIntent.getActivity(context, OpenCodes.REMINDER_START, start, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        val notification = builder.build()
        notifySafely(context, if (kind == ReminderKind.STREAK || kind == ReminderKind.NEXT_UP) START_NOTIFICATION_ID else NOTIFICATION_ID, notification)
    }
}

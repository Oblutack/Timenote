package com.oblutack.timenote

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.feature_timer.domain.breakEndText

private const val CHANNEL_ID = "breaks"
private const val NOTIFICATION_ID = 4104
private const val REQUEST_CODE = 4104
private const val EXTRA_TITLE = "title"
private const val EXTRA_MINUTES = "minutes"
private const val AWAKE_GRACE_MILLIS = 30_000L

/**
 * The note that a break is over (break coach). Built like the focus block chime: the processor is kept awake during the
 * break (it is short: 5 to 15 minutes), with an ordinary alarm as a safety net if the app was closed.
 */
object BreakEndScheduler {
    private var wakeLock: PowerManager.WakeLock? = null

    fun schedule(context: Context, delayMillis: Long, title: String, minutes: Int) {
        try {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val at = System.currentTimeMillis() + delayMillis.coerceAtLeast(0L)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context, title, minutes))
        } catch (e: Exception) {
            logError("BreakEnd", "Could not schedule the end of the break", e)
        }
        holdAwake(context, delayMillis.coerceAtLeast(0L) + AWAKE_GRACE_MILLIS)
    }

    /** No break is due any more, and the notification of an ended one is taken away. */
    fun cancel(context: Context) {
        cancelAlarm(context)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun cancelAlarm(context: Context) {
        releaseAwake()
        try {
            context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, "", 0))
        } catch (e: Exception) {
            logError("BreakEnd", "Could not cancel the end of the break", e)
        }
    }

    @Synchronized
    private fun holdAwake(context: Context, forMillis: Long) {
        try {
            releaseAwake()
            val power = context.getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "timenote:break").apply {
                setReferenceCounted(false)
                acquire(forMillis)
            }
        } catch (e: Exception) {
            logError("BreakEnd", "Could not keep the phone awake for the break", e)
        }
    }

    @Synchronized
    private fun releaseAwake() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (e: Exception) {
            logError("BreakEnd", "Could not let the phone sleep again", e)
        }
        wakeLock = null
    }

    private fun pendingIntent(context: Context, title: String, minutes: Int): PendingIntent {
        val intent = Intent(context, BreakEndReceiver::class.java).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_MINUTES, minutes)
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Shows "Ready to resume?" with a Resume button (soft sound, short vibration). Showing it again does not sound again. */
    fun show(context: Context, title: String, minutes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Breaks", NotificationManager.IMPORTANCE_DEFAULT).apply { enableVibration(true) }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val resume = PendingIntent.getService(
            context, REQUEST_CODE + 1, TimerForegroundService.resumeIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = breakEndText(minutes)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.ifBlank { "Break" })
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .addAction(0, "Resume", resume)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            logError("BreakEnd", "No permission to show the break notification", e)
        }
    }
}

/** Runs when the alarm goes off. */
class BreakEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
        if (minutes <= 0) return
        BreakEndScheduler.show(context, intent.getStringExtra(EXTRA_TITLE) ?: "", minutes)
    }
}

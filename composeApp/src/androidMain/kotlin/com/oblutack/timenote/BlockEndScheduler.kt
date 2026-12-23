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
import com.oblutack.timenote.feature_timer.domain.blockEndText

private const val CHANNEL_ID = "focus_blocks"
private const val NOTIFICATION_ID = 4103
private const val REQUEST_CODE = 4103
private const val EXTRA_TITLE = "title"
private const val EXTRA_MINUTES = "minutes"
/** The wake lock lets go on its own this long after the block is due, in case nothing releases it. */
private const val AWAKE_GRACE_MILLIS = 30_000L

/**
 * The chime for a full focus block. While a block counts down, the phone's processor is kept awake (a partial wake lock that
 * lets go by itself a little after the block is due), so the timer notices the moment the block is full even with the screen
 * off. That needs no special permission, unlike exact alarms, and costs a little battery only during the block. An ordinary
 * alarm is set as well, as a safety net for when the app has been closed: it can be late, but it is never missed.
 */
object BlockEndScheduler {
    private var wakeLock: PowerManager.WakeLock? = null

    fun schedule(context: Context, delayMillis: Long, title: String, minutes: Int) {
        try {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val at = System.currentTimeMillis() + delayMillis.coerceAtLeast(0L)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context, title, minutes))
        } catch (e: Exception) {
            logError("BlockEnd", "Could not schedule the end of the focus block", e)
        }
        holdAwake(context, delayMillis.coerceAtLeast(0L) + AWAKE_GRACE_MILLIS)
    }

    /** No block is due any more, and the notification of a full one is taken away. */
    fun cancel(context: Context) {
        cancelAlarm(context)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun cancelAlarm(context: Context) {
        releaseAwake()
        try {
            context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, "", 0))
        } catch (e: Exception) {
            logError("BlockEnd", "Could not cancel the end of the focus block", e)
        }
    }

    @Synchronized
    private fun holdAwake(context: Context, forMillis: Long) {
        try {
            releaseAwake()
            val power = context.getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "timenote:focus-block").apply {
                setReferenceCounted(false)
                acquire(forMillis)
            }
        } catch (e: Exception) {
            logError("BlockEnd", "Could not keep the phone awake for the focus block", e)
        }
    }

    @Synchronized
    private fun releaseAwake() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (e: Exception) {
            logError("BlockEnd", "Could not let the phone sleep again", e)
        }
        wakeLock = null
    }

    private fun pendingIntent(context: Context, title: String, minutes: Int): PendingIntent {
        val intent = Intent(context, BlockEndReceiver::class.java).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_MINUTES, minutes)
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Shows the notification (soft sound and a short vibration). Showing it again does not sound again. */
    fun show(context: Context, title: String, minutes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Its own channel, so it can be muted without touching the timer notification
            val channel = NotificationChannel(CHANNEL_ID, "Focus blocks", NotificationManager.IMPORTANCE_DEFAULT).apply {
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(context, OpenCodes.BLOCK_END, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.ifBlank { "Focus block" })
            .setContentText(blockEndText(minutes))
            .setStyle(NotificationCompat.BigTextStyle().bigText(blockEndText(minutes)))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            logError("BlockEnd", "No permission to show the focus block notification", e)
        }
    }
}

/** Runs when the alarm goes off. */
class BlockEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
        if (minutes <= 0) return
        BlockEndScheduler.show(context, intent.getStringExtra(EXTRA_TITLE) ?: "", minutes)
    }
}

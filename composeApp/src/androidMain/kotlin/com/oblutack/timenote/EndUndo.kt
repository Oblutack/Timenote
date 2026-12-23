package com.oblutack.timenote

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand

private const val NOTIFICATION_ID = 4105
private const val CHANNEL_ID = "SessionSavedChannel"
private const val SHOWN_MILLIS = 5_000L

/** "Session saved" with an Undo button, shown for five seconds after End from the notification. */
object EndUndoNotification {
    const val ACTION_UNDO = "com.oblutack.timenote.UNDO_END"

    fun show(context: Context, title: String, activeText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Session saved", NotificationManager.IMPORTANCE_LOW)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val open = PendingIntent.getActivity(
            context, OpenCodes.SESSION_SAVED,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val undo = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, EndUndoReceiver::class.java).setAction(ACTION_UNDO),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val name = title.ifBlank { "Untitled session" }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Session saved")
            .setContentText("$name \u00B7 $activeText")
            .setContentIntent(open)
            .addAction(0, "Undo", undo)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setTimeoutAfter(SHOWN_MILLIS)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // notifications were turned off in the meantime: nothing to show
        }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
}

/** The Undo button of the "Session saved" notification (only that notification can send it). */
class EndUndoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != EndUndoNotification.ACTION_UNDO) return
        (context.applicationContext as TimenoteApplication).container.sendTimerCommand(TimerServiceCommand.UNDO_END)
        EndUndoNotification.cancel(context)
    }
}

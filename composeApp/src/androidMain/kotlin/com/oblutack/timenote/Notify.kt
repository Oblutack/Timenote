package com.oblutack.timenote

import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationManagerCompat

/** Shows a notification. When the permission was taken away a moment ago there is nothing to show, and that is not an error. */
@SuppressLint("MissingPermission") // the callers check first; this covers the moment in between
fun notifySafely(context: Context, id: Int, notification: Notification) {
    try {
        NotificationManagerCompat.from(context).notify(id, notification)
    } catch (e: SecurityException) {
        // notifications were turned off in the meantime
    }
}

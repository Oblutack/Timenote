package com.oblutack.timenote

import com.oblutack.timenote.core.logError
import android.content.Context
import android.content.Intent
import android.os.Build
import com.oblutack.timenote.feature_timer.domain.SessionNotification
import com.oblutack.timenote.feature_timer.domain.TimerServiceManager

class AndroidTimerServiceManager(private val context: Context) : TimerServiceManager {
    override fun startService() {
        TimerTileState.running = true
        TimerTileState.paused = false
        if (TimerTileState.clockBaseMillis == 0L) TimerTileState.clockBaseMillis = System.currentTimeMillis()
        TimerTileState.refresh(context)
        try {
            val intent = Intent(context, TimerForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) { logError(TAG, "Could not start timer service", e) }
    }

    override fun stopService() {
        TimerTileState.running = false
        TimerTileState.paused = false
        TimerTileState.title = null
        TimerTileState.accentArgb = null
        TimerTileState.clockBaseMillis = 0L
        TimerTileState.refresh(context)
        try {
            val intent = Intent(context, TimerForegroundService::class.java).apply { action = "STOP" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) { logError(TAG, "Could not stop timer service", e) }
    }

    override fun updateNotification(notification: SessionNotification) {
        TimerTileState.running = true
        TimerTileState.paused = notification.isPaused
        TimerTileState.title = notification.title
        TimerTileState.accentArgb = notification.accentArgb
        TimerTileState.clockBaseMillis = notification.clockBaseMillis
        TimerTileState.refresh(context)
        try {
            val intent = Intent(context, TimerForegroundService::class.java)
            TimerForegroundService.writeNotification(intent, notification)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) { logError(TAG, "Could not update timer notification", e) }
    }

    override val supportsLiveUpdate: Boolean get() = Build.VERSION.SDK_INT >= 36

    override fun scheduleForgottenCheck(delayMillis: Long) = ForgottenTimerScheduler.schedule(context, delayMillis)

    override fun cancelForgottenCheck() = ForgottenTimerScheduler.cancel(context)

    override fun scheduleBlockEnd(delayMillis: Long, title: String, minutes: Int) = BlockEndScheduler.schedule(context, delayMillis, title, minutes)

    override fun cancelBlockEnd() = BlockEndScheduler.cancel(context)

    override fun announceBlockEnd(title: String, minutes: Int) {
        BlockEndScheduler.cancelAlarm(context)
        BlockEndScheduler.show(context, title, minutes)
    }

    override fun scheduleBreakEnd(delayMillis: Long, title: String, minutes: Int) = BreakEndScheduler.schedule(context, delayMillis, title, minutes)

    override fun cancelBreakEnd() = BreakEndScheduler.cancel(context)

    override fun announceBreakEnd(title: String, minutes: Int) {
        BreakEndScheduler.cancelAlarm(context)
        BreakEndScheduler.show(context, title, minutes)
    }

    override fun offerEndUndo(title: String, activeText: String) = EndUndoNotification.show(context, title, activeText)

    override fun cancelEndUndo() = EndUndoNotification.cancel(context)

    private companion object { const val TAG = "TimerService" }
}
package com.oblutack.timenote

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import com.oblutack.timenote.backup.EXTRA_OPEN_ROUTE
import com.oblutack.timenote.core.START_SESSION_ROUTE
import com.oblutack.timenote.core.WidgetMode
import com.oblutack.timenote.core.continueSessionRoute
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.widgetView
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand

/**
 * The home-screen Session widget: Start while idle, the running time with Pause and "+ Note" while a session runs, Resume while
 * it is paused. The time ticks on the phone's own chronometer, so nothing wakes up every second: the widget is redrawn only when
 * [TimerTileState.refresh] says the session changed.
 */
class TimerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = build(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    companion object {
        /** Redraws every Session widget on the home screens (nothing happens when there is none). */
        fun refreshAll(context: Context) {
            TodayWidgetProvider.refreshAll(context)
            WeekWidgetProvider.refreshAll(context)
            QuickNoteWidgetProvider.refreshAll(context)
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, TimerWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (e: Exception) { logError("TimerWidget", "Could not refresh the widget", e) }
        }

        internal fun build(context: Context): RemoteViews {
            val state = TimerTileState
            val view = widgetView(state.running, state.paused, state.title, state.lastTitle)
            val views = RemoteViews(context.packageName, R.layout.widget_session)
            views.setTextViewText(R.id.widget_label, view.label)
            views.setTextViewText(R.id.widget_title, view.title)
            views.setTextViewText(R.id.widget_primary, view.primary)
            views.setViewVisibility(R.id.widget_note, if (view.noteVisible) android.view.View.VISIBLE else android.view.View.GONE)
            views.setViewVisibility(R.id.widget_clock, if (view.clockVisible) android.view.View.VISIBLE else android.view.View.GONE)
            if (view.clockVisible) {
                // the clock counts up from the session's start (or from the start of the break) on the system chronometer
                val base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - state.clockBaseMillis).coerceAtLeast(0L)
                views.setChronometer(R.id.widget_clock, base, null, true)
            }
            // the session's folder colour tints the clock and the small label while it runs; without a folder they keep the widget's own colours
            // on a break it is amber, like in the app
            val accent = if (view.mode == WidgetMode.RUNNING) state.accentArgb else null
            val onBreak = view.mode == WidgetMode.ON_BREAK
            if (accent != null) {
                views.setTextColor(R.id.widget_clock, accent)
                views.setTextColor(R.id.widget_label, accent)
            } else {
                views.setThemedTextColor(context, R.id.widget_clock, if (onBreak) R.color.widget_pause else R.color.widget_text)
                views.setThemedTextColor(context, R.id.widget_label, if (onBreak) R.color.widget_pause else R.color.widget_text_muted)
            }
            views.setInt(R.id.widget_primary, "setBackgroundResource", if (view.mode == WidgetMode.ON_BREAK) R.drawable.widget_button_pause else R.drawable.widget_button_primary)

            val openTimer = openApp(context, OpenCodes.SESSION_WIDGET, "timer")
            wirePrimary(context, views, R.id.widget_primary, view.mode, OpenCodes.SESSION_WIDGET_BUTTON)
            when (view.mode) {
                WidgetMode.IDLE -> {
                    val last = state.lastId
                    views.setOnClickPendingIntent(R.id.widget_info, if (last != null) openApp(context, OpenCodes.SESSION_WIDGET_LAST, continueSessionRoute(last)) else openTimer)
                }
                WidgetMode.RUNNING, WidgetMode.ON_BREAK -> {
                    views.setOnClickPendingIntent(R.id.widget_note, openTimer)
                    views.setOnClickPendingIntent(R.id.widget_info, openTimer)
                }
            }
            return views
        }

        /**
         * A text colour that follows the phone when it goes from dark to light. A plain colour value would stay as it was when the
         * widget was last drawn: white numbers on the now white card. Before Android 12 the app redraws the widgets instead
         * (TimenoteApplication.onConfigurationChanged).
         */
        private fun RemoteViews.setThemedTextColor(context: Context, viewId: Int, colorRes: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setColor(viewId, "setTextColor", colorRes)
            else setTextColor(viewId, context.getColor(colorRes))
        }

        /**
         * The main button of a widget: Start opens the app and starts, Pause and Resume go straight to the session engine.
         * [firstCode] and the one after it are the request codes of its two PendingIntents.
         */
        internal fun wirePrimary(context: Context, views: RemoteViews, viewId: Int, mode: WidgetMode, firstCode: Int) {
            val pending = when (mode) {
                WidgetMode.IDLE -> openApp(context, firstCode, START_SESSION_ROUTE)
                WidgetMode.RUNNING -> command(context, firstCode + 1, TimerWidgetActions.PAUSE)
                WidgetMode.ON_BREAK -> command(context, firstCode + 2, TimerWidgetActions.RESUME)
            }
            views.setOnClickPendingIntent(viewId, pending)
        }

        internal fun openApp(context: Context, code: Int, route: String): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_OPEN_ROUTE, route)
            }
            return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun command(context: Context, code: Int, action: String): PendingIntent {
            val intent = Intent(context, TimerWidgetActionReceiver::class.java).setAction(action)
            return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}

object TimerWidgetActions {
    const val PAUSE = "com.oblutack.timenote.widget.PAUSE"
    const val RESUME = "com.oblutack.timenote.widget.RESUME"
}

/** Receives the widget's Pause and Resume taps (not exported: only this app's own widget can send them) and hands them to the engine. */
class TimerWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as TimenoteApplication).container
        when (intent.action) {
            TimerWidgetActions.PAUSE -> container.sendTimerCommand(TimerServiceCommand.PAUSE)
            TimerWidgetActions.RESUME -> container.sendTimerCommand(TimerServiceCommand.RESUME)
        }
    }
}

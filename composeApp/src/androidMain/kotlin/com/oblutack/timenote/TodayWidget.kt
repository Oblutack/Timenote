package com.oblutack.timenote

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.oblutack.timenote.core.StreakRules
import com.oblutack.timenote.core.WidgetMode
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.todayWidgetView
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_insights.domain.Goal
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** What the Today widget needs, kept up to date by the app (see TimenoteApplication) while the process lives. */
object TodayWidgetData {
    @Volatile var sessions: List<Timenote> = emptyList()
    @Volatile var goals: List<Goal> = emptyList()
    @Volatile var rules: StreakRules = StreakRules()
    /** False until the first real data arrived: the widget then keeps what it last drew instead of showing zeros. */
    @Volatile var loaded = false
}

/**
 * The home-screen Today widget: the work saved today, the daily goal as a bar, the streak and a Start / Pause / Resume button. It is
 * redrawn when sessions, goals or the session state change, and every half hour so a new day starts at zero.
 */
class TodayWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!TodayWidgetData.loaded) return
        val views = build(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    companion object {
        fun refreshAll(context: Context) {
            if (!TodayWidgetData.loaded) return
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (e: Exception) { logError("TodayWidget", "Could not refresh the widget", e) }
        }

        private fun build(context: Context): RemoteViews {
            val zone = TimeZone.currentSystemDefault()
            val today = Clock.System.now().toLocalDateTime(zone).date
            val state = TimerTileState
            val view = todayWidgetView(TodayWidgetData.sessions, TodayWidgetData.goals, TodayWidgetData.rules, today, zone, state.running, state.paused)
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            views.setTextViewText(R.id.today_total, view.total)
            views.setTextViewText(R.id.today_primary, view.primary)
            views.setViewVisibility(R.id.today_progress, if (view.goalPercent != null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.today_goal, if (view.goalLine != null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.today_streak, if (view.streak != null) View.VISIBLE else View.GONE)
            view.goalPercent?.let { views.setProgressBar(R.id.today_progress, 100, it, false) }
            view.goalLine?.let { views.setTextViewText(R.id.today_goal, it) }
            view.streak?.let { views.setTextViewText(R.id.today_streak, it) }
            views.setInt(R.id.today_primary, "setBackgroundResource", if (view.mode == WidgetMode.ON_BREAK) R.drawable.widget_button_pause else R.drawable.widget_button_primary)
            TimerWidgetProvider.wirePrimary(context, views, R.id.today_primary, view.mode, OpenCodes.TODAY_WIDGET_BUTTON)
            views.setOnClickPendingIntent(R.id.today_info, TimerWidgetProvider.openApp(context, OpenCodes.TODAY_WIDGET, "day"))
            return views
        }
    }
}

/**
 * The home-screen Quick note widget: one tap opens the small floating editor ([QuickNoteActivity]); the note goes into the running
 * session or the Inbox. The line under the title says which, and is redrawn when a session starts or ends.
 */
class QuickNoteWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = build(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    companion object {
        fun refreshAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, QuickNoteWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (e: Exception) { logError("QuickNoteWidget", "Could not refresh the widget", e) }
        }

        private fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_note)
            views.setTextViewText(R.id.quick_hint, if (TimerTileState.running) "To your session" else "To your Inbox")
            val intent = Intent(context, QuickNoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            val pending = PendingIntent.getActivity(context, 30, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.quick_root, pending)
            return views
        }
    }
}

/** The 1x1 Quick note widget: just the + button, opening the same small editor as the 2x1 one. */
class QuickNoteSmallWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_quick_note_small)
        val intent = Intent(context, QuickNoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        val pending = PendingIntent.getActivity(context, 30, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        views.setOnClickPendingIntent(R.id.quick_root, pending)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }
}

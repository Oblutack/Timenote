package com.oblutack.timenote

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.weekWidgetView
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The home-screen Week widget: this week's total, last week's, the best day, and the last eight weeks as a heatmap (weeks side by
 * side, Monday at the top, shaded against the person's own days). A day opens that day's page, the numbers open Insights. It uses the
 * sessions the Today widget already keeps up to date, and is redrawn with it and every half hour so a new day moves the grid along.
 */
class WeekWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!TodayWidgetData.loaded) return
        val views = build(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    companion object {
        private val CELLS = arrayOf(
        intArrayOf(R.id.wk_0_0, R.id.wk_0_1, R.id.wk_0_2, R.id.wk_0_3, R.id.wk_0_4, R.id.wk_0_5, R.id.wk_0_6),
        intArrayOf(R.id.wk_1_0, R.id.wk_1_1, R.id.wk_1_2, R.id.wk_1_3, R.id.wk_1_4, R.id.wk_1_5, R.id.wk_1_6),
        intArrayOf(R.id.wk_2_0, R.id.wk_2_1, R.id.wk_2_2, R.id.wk_2_3, R.id.wk_2_4, R.id.wk_2_5, R.id.wk_2_6),
        intArrayOf(R.id.wk_3_0, R.id.wk_3_1, R.id.wk_3_2, R.id.wk_3_3, R.id.wk_3_4, R.id.wk_3_5, R.id.wk_3_6),
        intArrayOf(R.id.wk_4_0, R.id.wk_4_1, R.id.wk_4_2, R.id.wk_4_3, R.id.wk_4_4, R.id.wk_4_5, R.id.wk_4_6),
        intArrayOf(R.id.wk_5_0, R.id.wk_5_1, R.id.wk_5_2, R.id.wk_5_3, R.id.wk_5_4, R.id.wk_5_5, R.id.wk_5_6),
        intArrayOf(R.id.wk_6_0, R.id.wk_6_1, R.id.wk_6_2, R.id.wk_6_3, R.id.wk_6_4, R.id.wk_6_5, R.id.wk_6_6),
        intArrayOf(R.id.wk_7_0, R.id.wk_7_1, R.id.wk_7_2, R.id.wk_7_3, R.id.wk_7_4, R.id.wk_7_5, R.id.wk_7_6),
        )
        private val LEVEL_SHAPES = intArrayOf(R.drawable.widget_heat_0, R.drawable.widget_heat_1, R.drawable.widget_heat_2, R.drawable.widget_heat_3, R.drawable.widget_heat_4)
        private val TODAY_SHAPES = intArrayOf(R.drawable.widget_heat_today_0, R.drawable.widget_heat_today_1, R.drawable.widget_heat_today_2, R.drawable.widget_heat_today_3, R.drawable.widget_heat_today_4)

        fun refreshAll(context: Context) {
            if (!TodayWidgetData.loaded) return
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, WeekWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (e: Exception) { logError("WeekWidget", "Could not refresh the widget", e) }
        }

        private fun build(context: Context): RemoteViews {
            val zone = TimeZone.currentSystemDefault()
            val today = Clock.System.now().toLocalDateTime(zone).date
            val view = weekWidgetView(TodayWidgetData.sessions, today, zone)
            val views = RemoteViews(context.packageName, R.layout.widget_week)
            views.setTextViewText(R.id.week_total, view.weekTotal)
            views.setViewVisibility(R.id.week_last, if (view.lastWeek != null) View.VISIBLE else View.GONE)
            view.lastWeek?.let { views.setTextViewText(R.id.week_last, it) }
            views.setTextViewText(R.id.week_best, view.bestDay ?: "No work in the last eight weeks")
            view.weeks.forEachIndexed { w, week ->
                week.forEachIndexed { d, cell ->
                    val id = CELLS[w][d]
                    if (cell.future) {
                        views.setViewVisibility(id, View.INVISIBLE)
                    } else {
                        views.setViewVisibility(id, View.VISIBLE)
                        views.setInt(id, "setBackgroundResource", (if (cell.today) TODAY_SHAPES else LEVEL_SHAPES)[cell.level])
                        views.setOnClickPendingIntent(id, TimerWidgetProvider.openApp(context, OpenCodes.WEEK_WIDGET_DAY + w * 7 + d, "day?day=" + cell.epochDay))
                    }
                }
            }
            views.setOnClickPendingIntent(R.id.week_info, TimerWidgetProvider.openApp(context, OpenCodes.WEEK_WIDGET, "insights"))
            return views
        }
    }
}

package com.oblutack.timenote

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.startTemplateRoute
import com.oblutack.timenote.core.templateButtons
import com.oblutack.timenote.feature_timer.domain.SessionTemplate

/** What the Templates widgets need, kept up to date by the app (see TimenoteApplication) while the process lives. */
object TemplatesWidgetData {
    @Volatile var templates: List<SessionTemplate> = emptyList()
    /** False until the templates were read once: the widget then keeps what it last drew instead of "No templates yet". */
    @Volatile var loaded = false
}

/** The buttons of one Templates widget layout: the ids of its buttons, the first request code of its taps, and where the empty note is. */
private class TemplatesLayout(
    val layout: Int, val buttons: IntArray, val firstCode: Int, val content: Int, val empty: Int, val root: Int,
    /** The rows of buttons and how many buttons each holds (a row with no button is hidden but keeps its height). */
    val rows: List<Pair<Int, Int>> = emptyList()
)

private val BAR = TemplatesLayout(
    R.layout.widget_templates_bar, intArrayOf(R.id.tpl_bar_0, R.id.tpl_bar_1, R.id.tpl_bar_2, R.id.tpl_bar_3), OpenCodes.TEMPLATES_BAR, R.id.tpl_bar_row, R.id.tpl_bar_empty, R.id.tpl_bar_root
)
private val BIG = TemplatesLayout(
    R.layout.widget_templates, intArrayOf(R.id.tpl_0, R.id.tpl_1, R.id.tpl_2, R.id.tpl_3, R.id.tpl_4, R.id.tpl_5), OpenCodes.TEMPLATES, R.id.tpl_content, R.id.tpl_empty, R.id.tpl_root,
    rows = listOf(R.id.tpl_row_1 to 3, R.id.tpl_row_2 to 3)
)

private fun buildTemplates(context: Context, spec: TemplatesLayout): RemoteViews {
    val views = RemoteViews(context.packageName, spec.layout)
    val buttons = templateButtons(TemplatesWidgetData.templates, spec.buttons.size)
    views.setViewVisibility(spec.content, if (buttons.isEmpty()) View.GONE else View.VISIBLE)
    views.setViewVisibility(spec.empty, if (buttons.isEmpty()) View.VISIBLE else View.GONE)
    spec.buttons.forEachIndexed { i, id ->
        val button = buttons.getOrNull(i)
        if (button == null) {
            views.setViewVisibility(id, View.GONE)
        } else {
            views.setViewVisibility(id, View.VISIBLE)
            views.setTextViewText(id, button.label)
            views.setOnClickPendingIntent(id, TimerWidgetProvider.openApp(context, spec.firstCode + i, startTemplateRoute(button.id)))
        }
    }
    var first = 0
    spec.rows.forEach { (row, size) ->
        views.setViewVisibility(row, if (first < buttons.size) View.VISIBLE else View.INVISIBLE)
        first += size
    }
    // With no templates the whole widget opens the timer, where one can be saved
    if (buttons.isEmpty()) views.setOnClickPendingIntent(spec.root, TimerWidgetProvider.openApp(context, spec.firstCode + 9, "timer"))
    return views
}

private fun refreshTemplates(context: Context, provider: Class<*>, spec: TemplatesLayout, tag: String) {
    if (!TemplatesWidgetData.loaded) return
    try {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, provider))
        if (ids.isEmpty()) return
        val views = buildTemplates(context, spec)
        ids.forEach { manager.updateAppWidget(it, views) }
    } catch (e: Exception) { logError(tag, "Could not refresh the widget", e) }
}

/** The 4 x 2 Templates widget: up to six template buttons; a tap starts a session from that template. */
class TemplatesWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!TemplatesWidgetData.loaded) return
        val views = buildTemplates(context, BIG)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    companion object {
        fun refreshAll(context: Context) {
            refreshTemplates(context, TemplatesWidgetProvider::class.java, BIG, "TemplatesWidget")
            refreshTemplates(context, TemplatesBarWidgetProvider::class.java, BAR, "TemplatesBarWidget")
        }
    }
}

/** The 4 x 1 Templates widget: up to four template buttons in one row. */
class TemplatesBarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!TemplatesWidgetData.loaded) return
        val views = buildTemplates(context, BAR)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }
}

package com.oblutack.timenote

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.projectWidgetView
import com.oblutack.timenote.core.startFolderRoute
import com.oblutack.timenote.feature_history.domain.ProjectFolder
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_timer.presentation.WidgetFolderPickerScreen
import com.oblutack.timenote.ui.theme.PlatformTheme
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** What the Project widgets need, kept up to date by the app (see TimenoteApplication) while the process lives. */
object ProjectWidgetData {
    @Volatile var sessions: List<Timenote> = emptyList()
    @Volatile var folders: List<ProjectFolder> = emptyList()
    @Volatile var loaded = false
}

private const val PREFS = "project_widgets"

private fun Context.widgetPrefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/**
 * The 2 x 2 Project widget: one folder (chosen when the widget is placed) with the time put in, a bar against its budget, the deadline
 * and a Start button that starts a session in that folder. Each widget remembers its own folder.
 */
class ProjectWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!ProjectWidgetData.loaded) return
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, build(context, it)) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val edit = context.widgetPrefs().edit()
        appWidgetIds.forEach { edit.remove(it.toString()) }
        edit.apply()
    }

    companion object {
        fun refreshAll(context: Context) {
            if (!ProjectWidgetData.loaded) return
            try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(ComponentName(context, ProjectWidgetProvider::class.java)).forEach { manager.updateAppWidget(it, build(context, it)) }
            } catch (e: Exception) { logError("ProjectWidget", "Could not refresh the widget", e) }
        }

        internal fun chooseFolder(context: Context, appWidgetId: Int, folderId: String) {
            context.widgetPrefs().edit().putString(appWidgetId.toString(), folderId).apply()
        }

        private fun build(context: Context, appWidgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_project)
            val folderId = context.widgetPrefs().getString(appWidgetId.toString(), null)
            val folder = ProjectWidgetData.folders.find { it.id == folderId && !it.isDeleted }
            // Two request codes per widget, apart from the other widgets' codes
            val code = 1000 + appWidgetId * 2
            if (folder == null) {
                views.setTextViewText(R.id.proj_name, "")
                views.setTextViewText(R.id.proj_headline, "No folder")
                views.setViewVisibility(R.id.proj_progress, View.GONE)
                views.setTextViewText(R.id.proj_detail, "This folder is gone. Remove the widget and add it again.")
                views.setViewVisibility(R.id.proj_primary, View.GONE)
                views.setOnClickPendingIntent(R.id.proj_root, TimerWidgetProvider.openApp(context, code, "timer"))
                return views
            }
            val zone = TimeZone.currentSystemDefault()
            val today = Clock.System.now().toLocalDateTime(zone).date
            val view = projectWidgetView(folder, ProjectWidgetData.sessions, today, zone)
            views.setTextViewText(R.id.proj_name, view.name.uppercase())
            views.setTextViewText(R.id.proj_headline, view.headline)
            views.setViewVisibility(R.id.proj_progress, if (view.percent != null) View.VISIBLE else View.GONE)
            view.percent?.let { views.setProgressBar(R.id.proj_progress, 100, it, false) }
            views.setTextViewText(R.id.proj_detail, view.detail.orEmpty())
            views.setViewVisibility(R.id.proj_primary, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.proj_primary, TimerWidgetProvider.openApp(context, code + 1, startFolderRoute(folder.id)))
            views.setOnClickPendingIntent(R.id.proj_info, TimerWidgetProvider.openApp(context, code, "folder_details/${folder.id}"))
            return views
        }
    }
}

/** Shown when a Project widget is placed: a floating card in the app's look with the folders to pick from. Cancelling places no widget. */
class ProjectWidgetConfigActivity : ComponentActivity() {
    // the app's colours over a transparent window, like the Quick note editor
    private val platformTheme by lazy {
        val phone = AndroidPlatformTheme(this)
        object : PlatformTheme by phone {
            override fun applySystemBars(background: Color, lightBackground: Boolean) = Unit
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val container = (application as TimenoteApplication).container
        setContent {
            WidgetFolderPickerScreen(
                container, platformTheme,
                onPick = { folder ->
                    ProjectWidgetProvider.chooseFolder(this, id, folder.id)
                    ProjectWidgetData.folders = container.sessionRepository.folders.value
                    ProjectWidgetData.sessions = container.sessionRepository.timenotes.value
                    ProjectWidgetData.loaded = true
                    AppWidgetManager.getInstance(this).updateAppWidget(id, RemoteViews(packageName, R.layout.widget_project))
                    ProjectWidgetProvider.refreshAll(this)
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                },
                onCancel = { finish() }
            )
        }
    }
}

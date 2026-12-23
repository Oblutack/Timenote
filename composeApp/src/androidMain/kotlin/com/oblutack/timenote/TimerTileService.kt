package com.oblutack.timenote

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.oblutack.timenote.backup.EXTRA_OPEN_ROUTE
import com.oblutack.timenote.core.START_SESSION_ROUTE
import com.oblutack.timenote.core.TileMode
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.core.tileView
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand

/** What the tile knows about the session; kept up to date by AndroidTimerServiceManager. */
object TimerTileState {
    @Volatile var running = false
    @Volatile var paused = false
    @Volatile var title: String? = null
    /** The folder's colour (ARGB) of the running session, tinting the Session widget's clock; null without a folder. */
    @Volatile var accentArgb: Int? = null
    /** The session clock counts up from here (wall clock): the start of the session, or of the break while paused. */
    @Volatile var clockBaseMillis = 0L
    /** The most recent saved session, offered by the widget while idle. */
    @Volatile var lastTitle: String? = null
    @Volatile var lastId: String? = null

    /** The tile while it is on screen (the shade is open); null otherwise. */
    @Volatile internal var listening: TimerTileService? = null

    /**
     * Redraws the tile: at once while the shade is open, otherwise the system is asked to wake the tile (it only does
     * something while the tile is added to Quick Settings).
     */
    fun refresh(context: Context) {
        TimerWidgetProvider.refreshAll(context)
        try {
            val open = listening
            if (open != null) {
                Handler(Looper.getMainLooper()).post { open.draw() }
            } else {
                TileService.requestListeningState(context, ComponentName(context, TimerTileService::class.java))
            }
        } catch (e: Exception) { logError("TimerTile", "Could not refresh the tile", e) }
    }
}

/**
 * Quick Settings tile: Start while idle (opens the timer and starts), Pause or Resume while a session runs. The subtitle
 * says what is going on. Long-press opens the timer.
 */
class TimerTileService : TileService() {

    override fun onStartListening() {
        TimerTileState.listening = this
        draw()
    }

    override fun onStopListening() {
        if (TimerTileState.listening === this) TimerTileState.listening = null
    }

    internal fun draw() {
        val tile = qsTile ?: return
        val view = tileView(TimerTileState.running, TimerTileState.paused, TimerTileState.title)
        tile.label = "Timenote"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification)
        tile.state = if (view.mode == TileMode.IDLE) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = view.subtitle
        tile.updateTile()
    }

    override fun onClick() {
        val view = tileView(TimerTileState.running, TimerTileState.paused, TimerTileState.title)
        when (view.mode) {
            TileMode.IDLE -> openAppAndStart()
            TileMode.RUNNING -> (application as TimenoteApplication).container.sendTimerCommand(TimerServiceCommand.PAUSE)
            TileMode.ON_BREAK -> (application as TimenoteApplication).container.sendTimerCommand(TimerServiceCommand.RESUME)
        }
    }

    /** A session starts in the app (it may ask for the notification permission first), so the app opens. */
    @SuppressLint("StartActivityAndCollapseDeprecated") // the old call is only used below Android 14
    private fun openAppAndStart() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_ROUTE, START_SESSION_ROUTE)
        }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val pending = PendingIntent.getActivity(this, OpenCodes.TILE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: Exception) { logError("TimerTile", "Could not open the app from the tile", e) }
    }
}

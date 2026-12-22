package com.oblutack.timenote

import android.app.Notification
import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import androidx.core.app.RemoteInput
import com.oblutack.timenote.feature_timer.domain.SessionNotification
import androidx.compose.ui.graphics.toArgb
import com.oblutack.timenote.feature_timer.domain.SessionStrip
import com.oblutack.timenote.feature_timer.domain.StripKind
import com.oblutack.timenote.feature_timer.domain.StripSegment
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand
import com.oblutack.timenote.ui.theme.Palette

/**
 * The notification of a running or paused session: title, folder, notes and focus block progress, a clock the phone ticks by
 * itself, a reply field that adds a note without opening the app, and Pause or Resume and End.
 */
class TimerForegroundService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val showNormalAgain = Runnable { current?.let { post(it) } }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(showNormalAgain)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            handler.removeCallbacks(showNormalAgain)
            current = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val commands = (application as TimenoteApplication).container.serviceCommands
        when (intent?.action) {
            ACTION_PAUSE -> commands.tryEmit(TimerServiceCommand.PAUSE)
            ACTION_RESUME -> commands.tryEmit(TimerServiceCommand.RESUME)
            ACTION_END -> commands.tryEmit(TimerServiceCommand.END)
            ACTION_NOTE -> {
                val text = intent.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(KEY_NOTE)?.toString()?.trim().orEmpty()
                // Without the app's screen there may be nobody listening: say so instead of pretending the note was added.
                val heard = commands.subscriptionCount.value > 0
                if (text.isNotEmpty() && heard && commands.tryEmit(TimerServiceCommand.AddNote(text))) {
                    flash(NOTE_ADDED)
                } else if (text.isNotEmpty()) {
                    flash(OPEN_FIRST)
                }
            }
            else -> intent?.let { readNotification(it) }?.let { current = it }
        }

        createNotificationChannel()
        val shown = current ?: SessionNotification("Timenote", "", System.currentTimeMillis(), false, null, null, false)
        post(shown)
        return START_NOT_STICKY
    }

    /** Shows [message] in place of the details for two seconds (a note was added), then the normal details again. */
    private fun flash(message: String) {
        flashMessage = message
        flashUntil = SystemClock.elapsedRealtime() + FLASH_MILLIS
        handler.removeCallbacks(showNormalAgain)
        handler.postDelayed(showNormalAgain, FLASH_MILLIS)
    }

    private fun post(n: SessionNotification) {
        val notification = build(n)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun build(n: SessionNotification): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseResume = serviceAction(if (n.isPaused) ACTION_RESUME else ACTION_PAUSE, 1)
        val end = serviceAction(ACTION_END, 2)

        val flashing = flashMessage != null && SystemClock.elapsedRealtime() < flashUntil
        val details = if (flashing) flashMessage.orEmpty() else n.details

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(n.title)
            .setContentText(details)
            .setContentIntent(open)
            .setOngoing(!n.isPaused)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setShowWhen(true)
            .setUsesChronometer(true) // counts up by itself: the session, or the break while paused
            .setWhen(n.clockBaseMillis)
            .addAction(
                NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Add note", noteIntent())
                    .addRemoteInput(RemoteInput.Builder(KEY_NOTE).setLabel("Add a note").build())
                    .setAllowGeneratedReplies(false)
                    .build()
            )
            .addAction(
                NotificationCompat.Action(
                    if (n.isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                    if (n.isPaused) "Resume" else "Pause", pauseResume
                )
            )
            .addAction(NotificationCompat.Action(android.R.drawable.ic_menu_close_clear_cancel, "End", end))
        n.accentArgb?.let { builder.setColor(it) }
        if (Build.VERSION.SDK_INT >= 36 && n.strip != null) {
            applyLiveUpdate(builder, n)
        } else {
            n.blockPercent?.let { builder.setProgress(100, it, false) }
        }

        // A locked screen only learns that a session runs, unless the person chose to show everything there.
        if (n.showOnLockScreen) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            builder.setPublicVersion(
                NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (n.isPaused) "Session on a break" else "Session running")
                    .setUsesChronometer(true)
                    .setWhen(n.clockBaseMillis)
                    .setOnlyAlertOnce(true)
                    .build()
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching { showOnWatch(builder, n, open) }
        return builder.build()
    }

    /**
     * A paired watch shows the session on its watch face and launcher as an Ongoing Activity: the running clock while working,
     * "On a break" while paused. It reuses this notification, so its Pause and End buttons come along.
     */
    private fun showOnWatch(builder: NotificationCompat.Builder, n: SessionNotification, open: PendingIntent) {
        val status = Status.Builder().apply {
            if (n.isPaused) {
                addTemplate("#label#").addPart("label", Status.TextPart("On a break"))
            } else {
                addTemplate("#time#").addPart("time", Status.StopwatchPart(n.clockBaseMillis))
            }
        }.build()
        OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
            .setStaticIcon(R.drawable.ic_notification)
            .setTouchIntent(open)
            .setStatus(status)
            .build()
            .apply(applicationContext)
    }

    /**
     * Android 16 shows an ongoing notification with a progress style as a Live Update: a chip in the status bar with the running
     * clock, and in the shade a bar of work (in the folder colour), breaks (amber) and a point for every note. Without a focus
     * block the bar is the session so far; with one it is the block filling.
     */
    private fun applyLiveUpdate(builder: NotificationCompat.Builder, n: SessionNotification) {
        val strip = n.strip ?: return
        val work = n.accentArgb ?: Palette.Blue.toArgb()
        val rest = Palette.Sand.toArgb()
        val style = NotificationCompat.ProgressStyle().setStyledByProgress(false)
        val block = n.blockPercent
        if (block != null) {
            style.setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(100).setColor(work)))
            style.setProgress(block)
        } else if (strip.segments.isNotEmpty()) {
            style.setProgressSegments(strip.segments.map {
                NotificationCompat.ProgressStyle.Segment(it.seconds).setColor(if (it.kind == StripKind.WORK) work else rest)
            })
            style.setProgressPoints(strip.noteAtSeconds.map { NotificationCompat.ProgressStyle.Point(it).setColor(Palette.White.toArgb()) })
            style.setProgress(strip.totalSeconds)
        } else {
            return
        }
        builder.setStyle(style)
        builder.setRequestPromotedOngoing(true)
    }

    private fun serviceAction(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this, requestCode, Intent(this, TimerForegroundService::class.java).apply { this.action = action },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** The reply field needs an intent the system can fill in, so this one is mutable (an explicit intent to this service only). */
    private fun noteIntent(): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getService(
            this, 3, Intent(this, TimerForegroundService::class.java).apply { action = ACTION_NOTE },
            mutable or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Active session", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        /** The "Resume" of the break-over notification: the same command as the Resume button of the session notification. */
        fun resumeIntent(context: Context): Intent = Intent(context, TimerForegroundService::class.java).setAction(ACTION_RESUME)

        private const val CHANNEL_ID = "TimerServiceChannel"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "STOP"
        private const val ACTION_PAUSE = "ACTION_PAUSE"
        private const val ACTION_RESUME = "ACTION_RESUME"
        private const val ACTION_END = "ACTION_END"
        private const val ACTION_NOTE = "ACTION_NOTE"
        private const val KEY_NOTE = "note"
        private const val NOTE_ADDED = "Note added"
        private const val OPEN_FIRST = "Open Timenote to add notes"
        private const val FLASH_MILLIS = 2_000L

        private const val X_TITLE = "title"
        private const val X_DETAILS = "details"
        private const val X_BASE = "base"
        private const val X_PAUSED = "paused"
        private const val X_ACCENT = "accent"
        private const val X_HAS_ACCENT = "hasAccent"
        private const val X_PERCENT = "percent"
        private const val X_LOCK = "lock"
        private const val X_SEG_KINDS = "segKinds"
        private const val X_SEG_SECONDS = "segSeconds"
        private const val X_NOTES = "noteAt"

        /** The notification as it was last shown, so a reply or a pause can show it again. */
        @Volatile private var current: SessionNotification? = null
        @Volatile private var flashMessage: String? = null
        @Volatile private var flashUntil = 0L

        fun writeNotification(intent: Intent, n: SessionNotification) {
            intent.putExtra(X_TITLE, n.title).putExtra(X_DETAILS, n.details).putExtra(X_BASE, n.clockBaseMillis)
                .putExtra(X_PAUSED, n.isPaused).putExtra(X_LOCK, n.showOnLockScreen)
                .putExtra(X_HAS_ACCENT, n.accentArgb != null).putExtra(X_ACCENT, n.accentArgb ?: 0)
                .putExtra(X_PERCENT, n.blockPercent ?: -1)
            n.strip?.let { st ->
                intent.putExtra(X_SEG_KINDS, st.segments.map { it.kind.ordinal }.toIntArray())
                    .putExtra(X_SEG_SECONDS, st.segments.map { it.seconds }.toIntArray())
                    .putExtra(X_NOTES, st.noteAtSeconds.toIntArray())
            }
        }

        private fun readNotification(intent: Intent): SessionNotification? {
            if (!intent.hasExtra(X_TITLE)) return null
            return SessionNotification(
                title = intent.getStringExtra(X_TITLE).orEmpty(),
                details = intent.getStringExtra(X_DETAILS).orEmpty(),
                clockBaseMillis = intent.getLongExtra(X_BASE, System.currentTimeMillis()),
                isPaused = intent.getBooleanExtra(X_PAUSED, false),
                accentArgb = if (intent.getBooleanExtra(X_HAS_ACCENT, false)) intent.getIntExtra(X_ACCENT, 0) else null,
                blockPercent = intent.getIntExtra(X_PERCENT, -1).takeIf { it >= 0 },
                showOnLockScreen = intent.getBooleanExtra(X_LOCK, false),
                strip = intent.getIntArrayExtra(X_SEG_KINDS)?.let { kinds ->
                    val seconds = intent.getIntArrayExtra(X_SEG_SECONDS) ?: IntArray(0)
                    SessionStrip(
                        kinds.zip(seconds.toList()).map { (k, sec) -> StripSegment(StripKind.entries.getOrElse(k) { StripKind.WORK }, sec) },
                        intent.getIntArrayExtra(X_NOTES)?.toList().orEmpty(),
                    )
                },
            )
        }
    }
}

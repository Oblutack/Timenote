package com.oblutack.timenote.di

import com.oblutack.timenote.core.SessionSilencer
import com.oblutack.timenote.core.DoNotDisturb
import androidx.compose.runtime.staticCompositionLocalOf
import com.oblutack.timenote.data.repository.GoalRepository
import com.oblutack.timenote.data.repository.DayPageRepository
import com.oblutack.timenote.data.repository.InboxRepository
import com.oblutack.timenote.data.repository.TemplateRepository
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.feature_timer.domain.AudioPlayer
import com.oblutack.timenote.feature_timer.domain.AudioRecorder
import com.oblutack.timenote.feature_timer.domain.TimerServiceCommand
import com.oblutack.timenote.feature_timer.domain.TimerServiceManager
import com.oblutack.timenote.feature_timer.presentation.TimerViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import com.oblutack.timenote.core.AppInfo
import com.oblutack.timenote.core.AudioFiles
import com.oblutack.timenote.core.BackupReminderCheck
import com.oblutack.timenote.backup.BackupRunner
import com.oblutack.timenote.drive.DriveSession
import com.oblutack.timenote.sync.SyncEngine
import com.oblutack.timenote.sync.AudioFetcher
import com.oblutack.timenote.sync.SyncManager

/**
 * Manual dependency injection: the platform entry point builds one of these and hands it to App().
 * ViewModels receive what they need through their constructors, so tests can pass fakes.
 */
class AppContainer(
    val sessionRepository: SessionRepository,
    val settingsRepository: SettingsRepository,
    /** The person's time goals. */
    val goalRepository: GoalRepository,
    /** The person's session templates. */
    val templateRepository: TemplateRepository,
    /** The person's Inbox of quick notes. */
    val inboxRepository: InboxRepository,
    /** The pages of the days. */
    val dayPageRepository: DayPageRepository,
    /** The smart folders (searches kept under a name). */
    val savedSearchRepository: com.oblutack.timenote.data.repository.SavedSearchRepository,
    val timerServiceManager: TimerServiceManager,
    val audioRecorder: AudioRecorder,
    val audioPlayer: AudioPlayer,
    /** Turns stored voice-memo references (file names) into real files on this device and back. */
    val audioFiles: AudioFiles,
    /** Export and import of a backup file (Settings). */
    val backupRunner: BackupRunner,
    /** Google Drive connection (Android only for now; null where there is none). Used by the debug panel until sync ships. */
    val driveSession: DriveSession? = null,
    /** One sync run with Google Drive (null until sync is available on the platform). */
    val syncEngine: SyncEngine? = null,
    /** What the settings screen, app start and background worker use to run and report syncs. */
    val syncManager: SyncManager? = null,
    /** Downloads voice memos recorded elsewhere when they are played (null when there is no sync). */
    val audioFetcher: AudioFetcher? = null,
    /** Decides when the system notification about backing up is due (Android's daily background check uses it). */
    val backupReminderCheck: BackupReminderCheck? = null,
    /** Decides whether a due reminder (streak, weekly review) is sent; null where there are no reminders. */
    val reminderCheck: com.oblutack.timenote.core.ReminderCheck? = null,
    /** App and system version, for the About section and bug reports. */
    val appInfo: AppInfo = AppInfo(),
    /** The phone's Do Not Disturb (null where the platform has none). */
    val doNotDisturb: DoNotDisturb? = null,
    /** The timer notification buttons emit here; TimerViewModel collects. */
    val serviceCommands: MutableSharedFlow<TimerServiceCommand> = MutableSharedFlow(extraBufferCapacity = 1)
) {
    /** Turns Do Not Disturb on for a running session when the person asked for it. */
    val sessionSilencer: SessionSilencer? = doNotDisturb?.let { SessionSilencer(it, settingsRepository) }

    /**
     * The session engine: one timer for the whole life of the app's process, shared by the timer screen, the notification
     * buttons, the Quick Settings tile and the home-screen widget. It is built the first time any of them needs it (so a
     * button pressed while the screen is closed still reaches a running session) and is never cleared with a screen.
     */
    val timerEngine: TimerViewModel by lazy {
        TimerViewModel(
            sessionRepository = sessionRepository,
            settingsRepository = settingsRepository,
            timerServiceManager = timerServiceManager,
            audioRecorder = audioRecorder,
            audioFiles = audioFiles,
            serviceCommands = serviceCommands,
            silencer = sessionSilencer
        )
    }

    /**
     * Sends a command (Pause, Resume, End, a note) to the running session from outside the app's screen: the engine is made
     * first, so there is always somebody listening. Call it on the main thread.
     */
    fun sendTimerCommand(command: TimerServiceCommand): Boolean {
        timerEngine
        return serviceCommands.tryEmit(command)
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided. Wrap the UI in CompositionLocalProvider(LocalAppContainer provides ...).")
}

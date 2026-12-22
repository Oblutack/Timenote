package com.oblutack.timenote

import com.oblutack.timenote.feature_timer.domain.ActiveSessionBackup
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.first
import android.app.Application
import android.content.Context
import android.os.Build
import com.oblutack.timenote.core.AppInfo
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.oblutack.timenote.data.database.ALL_MIGRATIONS
import com.oblutack.timenote.data.database.AppDatabase
import com.oblutack.timenote.data.repository.GoalRepository
import com.oblutack.timenote.data.repository.DayPageRepository
import com.oblutack.timenote.data.repository.InboxRepository
import com.oblutack.timenote.data.repository.TemplateRepository
import com.oblutack.timenote.data.database.DATABASE_VERSION
import com.oblutack.timenote.data.database.instantiateDatabase
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.data.repository.SettingsRepository
import com.oblutack.timenote.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.oblutack.timenote.feature_timer.domain.continueChips
import com.oblutack.timenote.core.DirectoryAudioFiles
import java.io.File
import com.oblutack.timenote.backup.AndroidBackupRunner
import com.oblutack.timenote.backup.BackupReminderScheduler
import com.oblutack.timenote.backup.BackupService
import com.oblutack.timenote.core.BackupReminderCheck
import com.oblutack.timenote.drive.AndroidDriveSession
import com.oblutack.timenote.sync.AndroidAudioNetworkPolicy
import com.oblutack.timenote.sync.AndroidAudioStorage
import com.oblutack.timenote.sync.AudioSync
import com.oblutack.timenote.sync.SyncEngine
import com.oblutack.timenote.sync.AndroidSyncScheduler
import com.oblutack.timenote.sync.SyncManager

// DataStore must be a process-wide singleton, hence the top-level delegate
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings.preferences_pb")

/**
 * Builds the dependency graph once per process. Activities and the foreground service read it
 * from here instead of rebuilding the database every time they are recreated.
 */
class TimenoteApplication : Application() {

    private companion object {
        const val DATABASE_NAME = "timenotes.db"
    }

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()

        backupDatabaseBeforeUpgrade(this, DATABASE_NAME, DATABASE_VERSION)
        val database = instantiateDatabase(
            Room.databaseBuilder(applicationContext, AppDatabase::class.java, DATABASE_NAME)
                .addMigrations(*ALL_MIGRATIONS)
        )
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val settingsRepository = SettingsRepository(dataStore)

        val audioDir = File(filesDir, "voice_memos")
        val dao = database.timenoteDao()
        val sessionRepository = SessionRepository(dao, appScope, settingsRepository, settingsRepository)

        // Google Drive sync: built here, started by nothing yet (the debug panel can run it; the settings screen comes later)
        val drive = AndroidDriveSession(this)
        val audioSync = AudioSync(dao, drive.store, AndroidAudioStorage(audioDir), AndroidAudioNetworkPolicy(this, settingsRepository))
        val syncEngine = SyncEngine(
            dao = dao,
            remote = drive.store,
            checkpoint = settingsRepository,
            deviceIdSource = settingsRepository,
            writeLock = sessionRepository.writeLock,
            accountId = { drive.accountId() },
            audio = audioSync
        )
        val syncManager = SyncManager(
            engine = syncEngine,
            session = drive,
            prefs = settingsRepository,
            scheduler = AndroidSyncScheduler(this),
            scope = appScope
        )
        // A burst of edits by the user leads to one sync shortly after (nothing happens while sync is off)
        appScope.launch { sessionRepository.localEdits.collect { syncManager.onLocalEdit() } }

        container = AppContainer(
            sessionRepository = sessionRepository,
            settingsRepository = settingsRepository,
            goalRepository = GoalRepository(database.goalDao()),
            templateRepository = TemplateRepository(database.templateDao()),
            dayPageRepository = DayPageRepository(database.dayPageDao()),
            inboxRepository = InboxRepository(database.inboxDao(), now = { System.currentTimeMillis() }),
            timerServiceManager = AndroidTimerServiceManager(this),
            doNotDisturb = AndroidDoNotDisturb(this),
            audioRecorder = AndroidAudioRecorder(this),
            audioPlayer = AndroidAudioPlayer(this),
            audioFiles = DirectoryAudioFiles(
                directory = audioDir.absolutePath,
                exists = { File(it).exists() }
            ),
            backupRunner = AndroidBackupRunner(
                context = this,
                service = BackupService(database.timenoteDao(), settingsRepository, writeLock = sessionRepository.writeLock),
                scope = appScope,
                audioDir = audioDir,
                onExported = {
                    settingsRepository.setLastBackupAt(System.currentTimeMillis())
                    BackupReminderScheduler.clearNotification(this@TimenoteApplication)
                }
            ),
            driveSession = drive,
            syncEngine = syncEngine,
            syncManager = syncManager,
            audioFetcher = audioSync,
            backupReminderCheck = BackupReminderCheck(dao, settingsRepository),
            reminderCheck = com.oblutack.timenote.core.ReminderCheck(dao, settingsRepository, DayPageRepository(database.dayPageDao())),
            appInfo = AppInfo(
                versionName = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty(),
                platformSummary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}"
            )
        )

        // Long-press on the icon: "Continue: <the session you worked on last>" follows the history
        appScope.launch {
            sessionRepository.timenotes
                .map { continueChips(it, limit = 1).firstOrNull() }
                .distinctUntilChanged()
                .collect { chip ->
                    LauncherShortcuts.setContinue(this@TimenoteApplication, chip)
                    // the home-screen widget offers the same session while idle
                    TimerTileState.lastId = chip?.id
                    TimerTileState.lastTitle = chip?.title
                    TimerWidgetProvider.refreshAll(this@TimenoteApplication)
                }
        }

        // A session that was running when the process was killed: the widgets and the tile say so from the start, even before the
        // app is opened (the session itself comes back with the engine)
        appScope.launch {
            val stored = settingsRepository.activeSessionBackupFlow.first() ?: return@launch
            val session = runCatching {
                Json { ignoreUnknownKeys = true; isLenient = true }.decodeFromString<ActiveSessionBackup>(stored)
            }.getOrNull() ?: return@launch
            if (TimerTileState.running) return@launch // the engine is already back
            TimerTileState.running = true
            TimerTileState.paused = session.isPaused
            TimerTileState.title = session.sessionTitle.ifBlank { null }
            TimerTileState.clockBaseMillis = session.lastPauseStartTimeMillis?.takeIf { session.isPaused } ?: session.startTimeMillis
            TimerTileState.refresh(this@TimenoteApplication)
        }

        // The home-screen Today widget: the saved work, the goals and the streak rules, redrawn when any of them changes
        appScope.launch {
            kotlinx.coroutines.flow.combine(sessionRepository.timenotes, container.goalRepository.goals, settingsRepository.streakRulesFlow) { sessions, goals, rules ->
                Triple(sessions, goals, rules)
            }.collect { (sessions, goals, rules) ->
                TodayWidgetData.sessions = sessions
                TodayWidgetData.goals = goals
                TodayWidgetData.rules = rules
                TodayWidgetData.loaded = true
                TodayWidgetProvider.refreshAll(this@TimenoteApplication)
                WeekWidgetProvider.refreshAll(this@TimenoteApplication)
            }
        }

        // The Project widgets follow the folders and the saved work
        appScope.launch {
            kotlinx.coroutines.flow.combine(sessionRepository.timenotes, sessionRepository.folders) { sessions, folders -> sessions to folders }
                .collect { (sessions, folders) ->
                    // The first value is the empty one before the database answered: a widget would call its folder gone
                    if (folders.isEmpty() && !ProjectWidgetData.loaded && dao.getAllFoldersOnce().any { !it.isDeleted }) return@collect
                    ProjectWidgetData.sessions = sessions
                    ProjectWidgetData.folders = folders
                    ProjectWidgetData.loaded = true
                    ProjectWidgetProvider.refreshAll(this@TimenoteApplication)
                }
        }

        // The Templates widgets follow the saved templates
        appScope.launch {
            container.templateRepository.templates.collect { templates ->
                TemplatesWidgetData.templates = templates
                TemplatesWidgetData.loaded = true
                TemplatesWidgetProvider.refreshAll(this@TimenoteApplication)
            }
        }

        // The first run of this version picks the theme: people who already use the app keep their dark look, a new
        // installation follows the phone. (An installation that was never updated is a new one.)
        val installInfo = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        val existingUser = installInfo != null && installInfo.firstInstallTime != installInfo.lastUpdateTime
        appScope.launch { settingsRepository.ensureThemeDefault(existingUser) }
        // The same for the welcome screens and tips: a new installation sees them, people who update do not
        appScope.launch { settingsRepository.ensureWelcomeDefault(existingUser) }

        // What has been in the trash for 30 days is removed for good (and from the cloud copy, when sync is on)
        sessionRepository.purgeOldTrash()

        // A quiet daily check for the backup reminder notification (only people without cloud sync ever get one)
        BackupReminderScheduler.schedule(this)

        // Reminders (all off until switched on): the chain of work follows the settings. At the start of the process it is only
        // made sure that a chain exists: the process may have been started to run a reminder that is due now
        appScope.launch {
            var first = true
            settingsRepository.reminderSettingsFlow.distinctUntilChanged().collect { settings ->
                if (first) { first = false; ReminderScheduler.ensure(this@TimenoteApplication, settings) }
                else ReminderScheduler.reschedule(this@TimenoteApplication, settings)
            }
        }

        // Move memos recorded by older versions out of the OS-clearable cache directory
        appScope.launch(Dispatchers.IO) {
            VoiceMemoMigration(applicationContext, database.timenoteDao()).run()
        }
    }
}

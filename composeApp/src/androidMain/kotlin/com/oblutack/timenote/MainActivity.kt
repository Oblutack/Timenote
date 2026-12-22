package com.oblutack.timenote

import com.oblutack.timenote.core.sharedNoteText
import com.oblutack.timenote.core.TextSharer
import com.oblutack.timenote.core.ScreenController
import com.oblutack.timenote.core.LocalScreenController
import android.content.pm.ActivityInfo
import android.view.WindowManager
import com.oblutack.timenote.core.LocalTextSharer
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import com.oblutack.timenote.core.LocalAppLocker
import com.oblutack.timenote.core.relockDue
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oblutack.timenote.backup.EXTRA_OPEN_ROUTE
import com.oblutack.timenote.core.LocalPermissionAsker
import com.oblutack.timenote.core.PermissionAsker

class MainActivity : FragmentActivity() {

    // A screen a tapped notification asked for; the app opens it once and clears this
    private var launchRoute by mutableStateOf<String?>(null)

    // Text or a link another app shared into Timenote; the app hands it to the timer once and clears this
    private var sharedText by mutableStateOf<String?>(null)

    private val platformTheme by lazy { AndroidPlatformTheme(this) }

    // App lock: whether it is on (null until the setting is read), whether the person has unlocked, and when the app was left
    private var lockEnabled by mutableStateOf<Boolean?>(null)
    private var unlocked by mutableStateOf(false)
    private var leftAtMillis: Long? = null
    private var unlockPromptKey by mutableStateOf(0)

    // whoever just proved who they are (also when turning the lock on in Settings) is not asked again at once
    private val appLocker by lazy { AndroidAppLocker(this, onAuthenticated = { unlocked = true }) }

    private fun requestUnlock() {
        appLocker.authenticate("Unlock Timenote") { }
    }

    /** The recents screen must not show the app's contents while the lock is on. */
    private fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hide)
        } else if (hide) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** Desk mode: the screen stays awake, turns to landscape and is dimmed; closing it puts everything back. */
    private val screenController = object : ScreenController {
        override fun setDeskMode(on: Boolean) {
            val attributes = window.attributes
            if (on) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                attributes.screenBrightness = DESK_MODE_BRIGHTNESS
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            window.attributes = attributes
        }
    }

    /** The phone's share sheet for a piece of text (a session exported as text or Markdown). */
    private val textSharer = object : TextSharer {
        override fun share(title: String, text: String) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            startActivity(Intent.createChooser(send, title))
        }
    }

    /** A session card: drawn as a picture in the cache folder and handed to the share sheet through the file provider. */
    private val cardSharer = object : com.oblutack.timenote.feature_history.presentation.CardSharer {
        override fun share(title: String, card: com.oblutack.timenote.feature_history.domain.SessionCard, style: com.oblutack.timenote.feature_history.presentation.CardStyle) {
            try {
                val dir = java.io.File(cacheDir, "shared").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() } // only the latest picture is kept
                val file = java.io.File(dir, "session-card.png")
                val bitmap = renderSessionCard(card, style)
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(send, title))
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Could not make the picture", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Saving a file the person picked the place for (export): the text waits here while the system file picker is open
    private var pendingSave: String? = null

    private fun writePendingTo(uri: android.net.Uri?) {
        val text = pendingSave
        pendingSave = null
        if (uri == null || text == null) return
        val saved = runCatching { contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
        android.widget.Toast.makeText(this, if (saved) "Saved" else "Could not save the file", android.widget.Toast.LENGTH_SHORT).show()
    }

    private val csvSaveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { writePendingTo(it) }
    private val markdownSaveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { writePendingTo(it) }

    private val fileSaver = object : com.oblutack.timenote.core.FileSaver {
        override fun save(suggestedName: String, mimeType: String, content: String) {
            pendingSave = content
            if (mimeType == "text/csv") csvSaveLauncher.launch(suggestedName) else markdownSaveLauncher.launch(suggestedName)
        }
    }

    // Opening a CSV file the person picks (import): the callback waits here while the system file picker is open
    private var pendingOpen: ((String?) -> Unit)? = null

    private val openLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = pendingOpen
        pendingOpen = null
        if (callback != null) {
            val text = uri?.let {
                runCatching {
                    contentResolver.openInputStream(it)?.use { stream -> stream.readBytes().takeIf { b -> b.size <= 20_000_000 }?.toString(Charsets.UTF_8) }
                }.getOrNull()
            }
            // a cancelled picker is not an error: nothing is said
            if (uri != null) callback(text)
        }
    }

    private val fileOpener = object : com.oblutack.timenote.core.FileOpener {
        override fun openText(onText: (String?) -> Unit) {
            pendingOpen = onText
            openLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel", "text/plain", "application/octet-stream"))
        }
    }

    // What to do once the permission question that is open right now has been answered
    private var afterPermissionQuestion: (() -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        // Yes or no: whoever asked carries on, and explains itself if the answer was no
        val next = afterPermissionQuestion
        afterPermissionQuestion = null
        next?.invoke()
    }

    /**
     * Permissions are asked for where they are needed: the microphone at the first voice memo, notifications at the
     * first session. Android shows its own question once; after a permanent "no" it answers at once without a dialog.
     */
    private val permissionAsker = object : PermissionAsker {
        override fun microphone(then: () -> Unit) = ask(Manifest.permission.RECORD_AUDIO, then)

        override fun notifications(then: () -> Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask(Manifest.permission.POST_NOTIFICATIONS, then) else then()
        }
    }

    private fun ask(permission: String, then: () -> Unit) {
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            then()
            return
        }
        afterPermissionQuestion = then
        permissionLauncher.launch(permission)
    }

    override fun onStart() {
        super.onStart()
        if (unlocked && relockDue(leftAtMillis, System.currentTimeMillis())) unlocked = false
        if (!unlocked) unlockPromptKey++

        // Coming to the foreground: sync, unless sync is off or it just happened
        (application as? TimenoteApplication)?.container?.syncManager?.onAppForeground()
    }

    override fun onStop() {
        super.onStop()
        leftAtMillis = System.currentTimeMillis()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_UNLOCKED, unlocked)
        leftAtMillis?.let { outState.putLong(STATE_LEFT_AT, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val container = (application as TimenoteApplication).container
        if (savedInstanceState != null) {
            // turned or recreated: a person who unlocked a moment ago is not asked again
            unlocked = savedInstanceState.getBoolean(STATE_UNLOCKED, false)
            leftAtMillis = if (savedInstanceState.containsKey(STATE_LEFT_AT)) savedInstanceState.getLong(STATE_LEFT_AT) else null
        }
        lifecycleScope.launch {
            container.settingsRepository.appLockFlow.collect { on ->
                if (on && !appLocker.isAvailable()) {
                    // the phone's screen lock was taken away: never lock the person out of their own notes
                    container.settingsRepository.setAppLock(false)
                } else {
                    lockEnabled = on
                    hideFromRecents(on)
                }
            }
        }
        // Only the first time: after a recreation, or when the app is opened again from the recent apps, the same intent comes
        // back, and it must not start or share something twice
        val again = savedInstanceState != null || (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!again) {
            launchRoute = intent?.getStringExtra(EXTRA_OPEN_ROUTE)
            sharedText = sharedTextOf(intent)
        }
        setContent {
            CompositionLocalProvider(LocalPermissionAsker provides permissionAsker, LocalTextSharer provides textSharer, com.oblutack.timenote.feature_history.presentation.LocalCardSharer provides cardSharer, com.oblutack.timenote.core.LocalFileSaver provides fileSaver, com.oblutack.timenote.core.LocalFileOpener provides fileOpener, LocalScreenController provides screenController, LocalAppLocker provides appLocker) {
                val enabled = lockEnabled
                if (enabled == null) {
                    // the lock setting is being read: nothing of the app is shown yet
                    Box(Modifier.fillMaxSize())
                } else App(
                    container,
                    launchRoute = launchRoute,
                    onLaunchRouteHandled = { launchRoute = null },
                    sharedText = sharedText,
                    onSharedTextHandled = { sharedText = null },
                    platformTheme = platformTheme,
                    locked = enabled && !unlocked,
                    unlockPromptKey = unlockPromptKey,
                    onUnlock = ::requestUnlock
                )
            }
        }
    }

    // A tapped notification while the app is already open
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchRoute = intent.getStringExtra(EXTRA_OPEN_ROUTE)
        sharedTextOf(intent)?.let { sharedText = it }
    }

    /** What "Share" from another app brought: its text (and subject) as a note, or null when it was not a text share. */
    private fun sharedTextOf(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/") != true) return null
        return sharedNoteText(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
    }

    private companion object {
        const val STATE_UNLOCKED = "unlocked"
        const val STATE_LEFT_AT = "left_at"

        /** The screen brightness in Desk mode, 0 (darkest) to 1. */
        const val DESK_MODE_BRIGHTNESS = 0.2f
    }
}

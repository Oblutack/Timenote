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
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oblutack.timenote.backup.EXTRA_OPEN_ROUTE
import com.oblutack.timenote.core.LocalPermissionAsker
import com.oblutack.timenote.core.PermissionAsker

class MainActivity : ComponentActivity() {

    // A screen a tapped notification asked for; the app opens it once and clears this
    private var launchRoute by mutableStateOf<String?>(null)

    // Text or a link another app shared into Timenote; the app hands it to the timer once and clears this
    private var sharedText by mutableStateOf<String?>(null)

    private val platformTheme by lazy { AndroidPlatformTheme(this) }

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
        // Coming to the foreground: sync, unless sync is off or it just happened
        (application as? TimenoteApplication)?.container?.syncManager?.onAppForeground()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val container = (application as TimenoteApplication).container
        launchRoute = intent?.getStringExtra(EXTRA_OPEN_ROUTE)
        // only the first time: after a recreation the same intent comes back and must not be shared twice
        if (savedInstanceState == null) sharedText = sharedTextOf(intent)
        setContent {
            CompositionLocalProvider(LocalPermissionAsker provides permissionAsker, LocalTextSharer provides textSharer, LocalScreenController provides screenController) {
                App(
                    container,
                    launchRoute = launchRoute,
                    onLaunchRouteHandled = { launchRoute = null },
                    sharedText = sharedText,
                    onSharedTextHandled = { sharedText = null },
                    platformTheme = platformTheme
                )
            }
        }
    }

    // A tapped notification while the app is already open
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launchRoute = intent.getStringExtra(EXTRA_OPEN_ROUTE)
        sharedTextOf(intent)?.let { sharedText = it }
    }

    /** What "Share" from another app brought: its text (and subject) as a note, or null when it was not a text share. */
    private fun sharedTextOf(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/") != true) return null
        return sharedNoteText(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
    }

    private companion object {
        /** The screen brightness in Desk mode, 0 (darkest) to 1. */
        const val DESK_MODE_BRIGHTNESS = 0.2f
    }
}

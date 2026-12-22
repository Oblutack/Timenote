package com.oblutack.timenote

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import com.oblutack.timenote.core.LocalPermissionAsker
import com.oblutack.timenote.core.PermissionAsker
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.feature_timer.presentation.QuickNoteScreen
import com.oblutack.timenote.ui.theme.PlatformTheme

/**
 * The floating note editor of the Quick note widget: a small card over whatever is on screen, not the whole app. A note goes into the
 * running session, or into the Inbox when none runs. Not exported: only the widget opens it.
 */
class QuickNoteActivity : ComponentActivity() {
    // the app's colours, but the window stays transparent: the card floats over whatever is behind it
    private val platformTheme by lazy {
        val phone = AndroidPlatformTheme(this)
        object : PlatformTheme by phone {
            override fun applySystemBars(background: Color, lightBackground: Boolean) = Unit
        }
    }

    // the microphone is asked for here, the first time a voice note is started from the card; a "no" ends in the usual hint
    private var afterPermissionQuestion: (() -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val next = afterPermissionQuestion
        afterPermissionQuestion = null
        next?.invoke()
    }
    private val permissionAsker = object : PermissionAsker {
        override fun microphone(then: () -> Unit) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { then(); return }
            afterPermissionQuestion = then
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        override fun notifications(then: () -> Unit) = then()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val container = (application as TimenoteApplication).container
        setContent {
            CompositionLocalProvider(LocalPermissionAsker provides permissionAsker) {
                QuickNoteScreen(container, platformTheme) { message ->
                    if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }
}

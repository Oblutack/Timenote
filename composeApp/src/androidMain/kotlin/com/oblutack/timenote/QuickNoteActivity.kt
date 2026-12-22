package com.oblutack.timenote

import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val container = (application as TimenoteApplication).container
        setContent {
            QuickNoteScreen(container, platformTheme) { message ->
                if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
}

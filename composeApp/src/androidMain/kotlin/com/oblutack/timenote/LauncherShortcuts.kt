package com.oblutack.timenote

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.oblutack.timenote.backup.EXTRA_OPEN_ROUTE
import com.oblutack.timenote.core.continueShortcutLabel
import com.oblutack.timenote.core.continueSessionRoute
import com.oblutack.timenote.core.logError
import com.oblutack.timenote.feature_timer.domain.ContinueChip

/** The launcher icon's long-press menu: "Start a session" is fixed (shortcuts.xml), "Continue: ..." is kept up to date here. */
object LauncherShortcuts {
    private const val CONTINUE_ID = "continue_last"

    fun setContinue(context: Context, chip: ContinueChip?) {
        try {
            if (chip == null) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(CONTINUE_ID))
                return
            }
            val label = continueShortcutLabel(chip.title)
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra(EXTRA_OPEN_ROUTE, continueSessionRoute(chip.id))
            }
            val shortcut = ShortcutInfoCompat.Builder(context, CONTINUE_ID)
                .setShortLabel("Continue")
                .setLongLabel(label)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_notification))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.setDynamicShortcuts(context, listOf(shortcut))
        } catch (e: Exception) { logError("LauncherShortcuts", "Could not update the launcher shortcut", e) }
    }
}

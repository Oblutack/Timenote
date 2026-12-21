package com.oblutack.timenote

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.oblutack.timenote.core.DndLevel
import com.oblutack.timenote.core.DoNotDisturb
import com.oblutack.timenote.core.logError

class AndroidDoNotDisturb(private val context: Context) : DoNotDisturb {
    private val manager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun hasAccess(): Boolean = try {
        manager.isNotificationPolicyAccessGranted
    } catch (e: Exception) { false }

    override fun level(): DndLevel = when (manager.currentInterruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_ALL -> DndLevel.Off
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> DndLevel.Priority
        NotificationManager.INTERRUPTION_FILTER_ALARMS, NotificationManager.INTERRUPTION_FILTER_NONE -> DndLevel.Strict
        else -> DndLevel.Unknown
    }

    override fun setLevel(level: DndLevel) {
        val filter = when (level) {
            DndLevel.Off -> NotificationManager.INTERRUPTION_FILTER_ALL
            DndLevel.Priority -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else -> return
        }
        try { manager.setInterruptionFilter(filter) } catch (e: Exception) { logError("DoNotDisturb", "Could not change Do Not Disturb", e) }
    }

    override fun openAccessScreen() {
        try {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { logError("DoNotDisturb", "Could not open the Do Not Disturb access screen", e) }
    }
}

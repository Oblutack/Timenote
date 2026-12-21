package com.oblutack.timenote.core

import com.oblutack.timenote.data.repository.SettingsRepository
import kotlinx.coroutines.flow.first

/** How much of the phone's Do Not Disturb is on. */
enum class DndLevel {
    /** Do Not Disturb is off: everything comes through. */
    Off,
    /** On, letting through what the person allowed (alarms, starred contacts and so on). */
    Priority,
    /** On, letting through alarms only, or nothing at all. */
    Strict,
    /** The phone did not say. */
    Unknown
}

/** The phone's Do Not Disturb. Changing it needs the person to have granted "Do Not Disturb access" to the app. */
interface DoNotDisturb {
    fun hasAccess(): Boolean
    fun level(): DndLevel
    fun setLevel(level: DndLevel)
    /** Opens the system screen where the person grants the access. */
    fun openAccessScreen()
}

/**
 * Turns Do Not Disturb on while a session runs and off again afterwards, only when the person asked for it (Settings) and
 * granted the access. It never touches Do Not Disturb the person has on already, and never switches it off if the person
 * changed it themselves during the session.
 */
class SessionSilencer(
    private val dnd: DoNotDisturb,
    private val settings: SettingsRepository
) {
    suspend fun silence() {
        if (!settings.silenceDuringSessionsFlow.first() || !dnd.hasAccess()) return
        if (settings.dndSetBySessionFlow.first()) return // already on because of this session
        if (dnd.level() != DndLevel.Off) return // the person has it on already: leave it as it is
        // written down first, so that after a crash the next start still knows to switch it off
        settings.setDndSetBySession(true)
        dnd.setLevel(DndLevel.Priority)
    }

    /** The session is over (or its leftovers are found at app start): back to how it was. Safe to call any time. */
    suspend fun restore() {
        if (!settings.dndSetBySessionFlow.first()) return
        settings.setDndSetBySession(false)
        // only if it is still the setting made for the session; if the person changed it, it is theirs now
        if (dnd.hasAccess() && dnd.level() == DndLevel.Priority) dnd.setLevel(DndLevel.Off)
    }
}

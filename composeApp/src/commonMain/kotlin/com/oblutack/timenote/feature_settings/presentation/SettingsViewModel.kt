package com.oblutack.timenote.feature_settings.presentation

import com.oblutack.timenote.ui.theme.ThemeMode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oblutack.timenote.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color

class SettingsViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    val enableBackgroundBlur = settingsRepository.enableBackgroundBlurFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun toggleBackgroundBlur(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBackgroundBlur(enabled)
        }
    }

    val useMonochromeNodes = settingsRepository.useMonochromeNodesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val customColors = settingsRepository.customColorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun toggleMonochromeNodes(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setMonochromeNodes(enabled)
        }
    }

    val enableHaptics = settingsRepository.enableHapticsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun toggleHaptics(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHaptics(enabled)
        }
    }

    val showSessionOnLockScreen = settingsRepository.showSessionOnLockScreenFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val breakCoach = settingsRepository.breakCoachFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val breakSuggestions = settingsRepository.breakSuggestionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val askEnergy = settingsRepository.askEnergyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val streakRules = settingsRepository.streakRulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.oblutack.timenote.core.StreakRules())

    val reminders = settingsRepository.reminderSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.oblutack.timenote.core.ReminderSettings())

    fun updateReminders(change: (com.oblutack.timenote.core.ReminderSettings) -> com.oblutack.timenote.core.ReminderSettings) {
        viewModelScope.launch { settingsRepository.updateReminders(change) }
    }

    fun setStreakMinMinutes(minutes: Int) { viewModelScope.launch { settingsRepository.setStreakMinMinutes(minutes) } }

    fun toggleStreakRestDay(isoDay: Int) { viewModelScope.launch { settingsRepository.toggleStreakRestDay(isoDay) } }

    val appLock = settingsRepository.appLockFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setAppLock(enabled: Boolean) { viewModelScope.launch { settingsRepository.setAppLock(enabled) } }

    fun setAskEnergy(enabled: Boolean) { viewModelScope.launch { settingsRepository.setAskEnergy(enabled) } }
    fun setBreakCoach(enabled: Boolean) { viewModelScope.launch { settingsRepository.setBreakCoach(enabled) } }

    fun setBreakSuggestions(enabled: Boolean) { viewModelScope.launch { settingsRepository.setBreakSuggestions(enabled) } }

    fun setShowSessionOnLockScreen(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowSessionOnLockScreen(enabled) }
    }

    val silenceDuringSessions = settingsRepository.silenceDuringSessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setSilenceDuringSessions(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSilenceDuringSessions(enabled) }
    }

    /** Null while it is being read; the screen shows the dark theme until it is known. */
    val themeMode = settingsRepository.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    val dynamicColors = settingsRepository.dynamicColorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setDynamicColors(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColors(enabled) }
    }

    fun addCustomColor(hexString: String) {
        viewModelScope.launch {
            val cleanHex = hexString.removePrefix("#").uppercase()
            // Ensure it's a valid 6-character hex code
            if (cleanHex.length == 6) {
                try {
                    // 1. Add FF for 100% opacity
                    val fullHex = "FF$cleanHex"
                    // 2. Parse the raw ARGB value safely
                    val rawArgb = fullHex.toLongOrNull(16)

                    if (rawArgb != null) {
                        // 3. Create a native Compose Color, then extract its encoded internal ULong value!
                        val composeEncodedLong = Color(rawArgb).value.toLong()

                        // 4. Save the safe, encoded Compose value to DataStore
                        settingsRepository.addCustomColor(composeEncodedLong)
                    }
                } catch (e: Exception) {
                    // Ignore invalid inputs
                }
            }
        }
    }

    fun addPickedColor(color: Color) {
        viewModelScope.launch { // <-- Cleaned up!
            // Extracts the raw ULong and saves it to DataStore
            settingsRepository.addCustomColor(color.value.toLong())
        }
    }
    fun deleteCustomColor(colorLong: Long) {
        viewModelScope.launch {
            settingsRepository.removeCustomColor(colorLong)
        }
    }
}

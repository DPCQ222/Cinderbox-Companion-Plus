package com.sdvsync.ui.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the active Stardew season across the app.
 * Automatically updated from the player's most recently played save on Dashboard,
 * defaulting to the current calendar season when no saves are loaded.
 */
object SeasonThemeHolder {
    private val _season = MutableStateFlow(StardewSeason.fromCurrentCalendar())
    val season: StateFlow<StardewSeason> = _season.asStateFlow()

    fun updateFromSaveSeason(rawSeason: String?) {
        _season.value = StardewSeason.fromSaveSeason(rawSeason)
    }
}

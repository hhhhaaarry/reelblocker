package io.github.hhhhaaarry.reelblocker.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Un solo archivo de preferencias en el almacenamiento privado de la app (N1, N2).
private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Guarda y lee los ajustes de bloqueo (R10) y si ya se hizo el primer arranque (R15). */
class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsStore

    val settings: Flow<BlockSettings> = store.data.map { prefs ->
        // Missing keys fall back to the strict defaults (C5).
        val defaults = BlockSettings.STRICT
        BlockSettings(
            enabled = prefs[ENABLED] ?: defaults.enabled,
            stories = prefs[STORIES]?.let { name -> StoriesLevel.entries.firstOrNull { it.name == name } }
                ?: defaults.stories,
            reelsTab = prefs[REELS_TAB] ?: defaults.reelsTab,
            reelsChain = prefs[REELS_CHAIN] ?: defaults.reelsChain,
            suggestions = prefs[SUGGESTIONS] ?: defaults.suggestions,
            exploreGrid = prefs[EXPLORE_GRID] ?: defaults.exploreGrid,
        )
    }

    val onboardingDone: Flow<Boolean> = store.data.map { it[ONBOARDING_DONE] ?: false }

    suspend fun save(settings: BlockSettings) {
        store.edit { prefs ->
            prefs[ENABLED] = settings.enabled
            prefs[STORIES] = settings.stories.name
            prefs[REELS_TAB] = settings.reelsTab
            prefs[REELS_CHAIN] = settings.reelsChain
            prefs[SUGGESTIONS] = settings.suggestions
            prefs[EXPLORE_GRID] = settings.exploreGrid
        }
    }

    suspend fun completeOnboarding(settings: BlockSettings) {
        save(settings)
        store.edit { it[ONBOARDING_DONE] = true }
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val STORIES = stringPreferencesKey("stories")
        val REELS_TAB = booleanPreferencesKey("reels_tab")
        val REELS_CHAIN = booleanPreferencesKey("reels_chain")
        val SUGGESTIONS = booleanPreferencesKey("suggestions")
        val EXPLORE_GRID = booleanPreferencesKey("explore_grid")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }
}

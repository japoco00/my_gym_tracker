package com.jacopo.mygymtracker.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.jacopo.mygymtracker.domain.model.ThemeMode
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Persists [UserSettings] in Preferences DataStore. */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {
    /** Emits the current settings; unreadable storage falls back to defaults. */
    fun observeSettings(): Flow<UserSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toSettings() }

    /**
     * Rewrites the settings as [transform] of the stored ones, in one DataStore transaction,
     * so quick successive changes build on each other instead of overwriting each other.
     */
    suspend fun update(transform: (UserSettings) -> UserSettings) {
        dataStore.edit { preferences -> preferences.store(transform(preferences.toSettings())) }
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        dataStore.edit { it[WEIGHT_UNIT] = unit.name }
    }

    /** Stores the default rest duration, never shorter than one [UserSettings.REST_STEP_SECONDS] step. */
    suspend fun setRestSeconds(seconds: Int) {
        dataStore.edit { it[REST_SECONDS] = seconds.coerceAtLeast(UserSettings.REST_STEP_SECONDS) }
    }

    /** Adds [plate] to the plates owned in [unit], or removes it if already there. */
    suspend fun togglePlate(unit: WeightUnit, plate: Double) {
        dataStore.edit { preferences ->
            val key = platesKey(unit)
            val owned = preferences[key] ?: unit.defaultPlates.map { it.toString() }.toSet()
            val value = plate.toString()
            preferences[key] = if (value in owned) owned - value else owned + value
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[DYNAMIC_COLOR] = enabled }
    }

    /** Stores [argb] as the palette's seed, always opaque. */
    suspend fun setSeedColor(argb: Int) {
        dataStore.edit { it[SEED_COLOR] = argb.opaque() }
    }

    suspend fun setAutoStartRest(enabled: Boolean) {
        dataStore.edit { it[AUTO_START_REST] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[KEEP_SCREEN_ON] = enabled }
    }

    /** Stores [name] without surrounding blanks. */
    suspend fun setName(name: String) {
        dataStore.edit { it[NAME] = name.trim() }
    }

    /** Replaces every setting at once, as when restoring a backup. */
    suspend fun replaceAll(settings: UserSettings) = update { settings }

    /** Missing or unknown values fall back to the [UserSettings] defaults. */
    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            weightUnit = this[WEIGHT_UNIT]
                ?.let { name -> WeightUnit.entries.find { it.name == name } }
                ?: defaults.weightUnit,
            restSeconds = this[REST_SECONDS] ?: defaults.restSeconds,
            plates = WeightUnit.entries.associateWith { unit ->
                this[platesKey(unit)]
                    ?.mapNotNull { it.toDoubleOrNull() }
                    ?.sortedDescending()
                    ?: defaults.plates.getValue(unit)
            },
            themeMode = this[THEME_MODE]
                ?.let { name -> ThemeMode.entries.find { it.name == name } }
                ?: defaults.themeMode,
            dynamicColor = this[DYNAMIC_COLOR] ?: defaults.dynamicColor,
            seedColor = this[SEED_COLOR] ?: defaults.seedColor,
            autoStartRest = this[AUTO_START_REST] ?: defaults.autoStartRest,
            keepScreenOn = this[KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
            name = this[NAME] ?: defaults.name,
        )
    }

    /**
     * Writes every setting, normalised: rest at least one [UserSettings.REST_STEP_SECONDS] step,
     * plates limited to each unit's [WeightUnit.plateOptions], an opaque seed, a trimmed name.
     */
    private fun MutablePreferences.store(settings: UserSettings) {
        this[WEIGHT_UNIT] = settings.weightUnit.name
        this[REST_SECONDS] = settings.restSeconds.coerceAtLeast(UserSettings.REST_STEP_SECONDS)
        WeightUnit.entries.forEach { unit ->
            this[platesKey(unit)] = (settings.plates[unit] ?: unit.defaultPlates)
                .filter { it in unit.plateOptions }
                .map { it.toString() }
                .toSet()
        }
        this[THEME_MODE] = settings.themeMode.name
        this[DYNAMIC_COLOR] = settings.dynamicColor
        this[SEED_COLOR] = settings.seedColor.opaque()
        this[AUTO_START_REST] = settings.autoStartRest
        this[KEEP_SCREEN_ON] = settings.keepScreenOn
        this[NAME] = settings.name.trim()
    }

    private companion object {
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val REST_SECONDS = intPreferencesKey("rest_seconds")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SEED_COLOR = intPreferencesKey("seed_color")
        val AUTO_START_REST = booleanPreferencesKey("auto_start_rest")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val NAME = stringPreferencesKey("name")

        /** A see-through seed would tint nothing; the alpha byte is forced to FF. */
        fun Int.opaque() = this or 0xFF000000.toInt()

        /** Plates as `Double.toString()` texts; a missing key means the [WeightUnit.defaultPlates]. */
        fun platesKey(unit: WeightUnit) = stringSetPreferencesKey("plates_${unit.name.lowercase()}")
    }
}
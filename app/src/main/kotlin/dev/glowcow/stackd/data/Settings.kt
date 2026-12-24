package dev.glowcow.stackd.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Colour scheme of the app itself; cards keep their own colours. */
enum class Palette { WARM, CLASSIC }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val palette: Palette = Palette.CLASSIC,
    val maxBrightness: Boolean = true,
    /** Fetch fresh copies of the passes in the background, every [updateHours]. */
    val autoUpdate: Boolean = false,
    val updateHours: Int = 6,
    /** Notify about every changed field, not only the ones the issuer marks for it. */
    val notifyAllChanges: Boolean = false,
    /** Look for a new version of the app once a week. */
    val appUpdate: Boolean = false,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    private val paletteKey = stringPreferencesKey("palette")
    private val brightnessKey = booleanPreferencesKey("max_brightness")
    private val autoUpdateKey = booleanPreferencesKey("auto_update")
    private val updateHoursKey = intPreferencesKey("update_hours")
    private val notifyAllKey = booleanPreferencesKey("notify_all_changes")
    private val appUpdateKey = booleanPreferencesKey("app_update")

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            theme = prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            palette = prefs[paletteKey]?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: Palette.CLASSIC,
            maxBrightness = prefs[brightnessKey] ?: true,
            autoUpdate = prefs[autoUpdateKey] ?: false,
            updateHours = prefs[updateHoursKey] ?: 6,
            notifyAllChanges = prefs[notifyAllKey] ?: false,
            appUpdate = prefs[appUpdateKey] ?: false,
        )
    }

    suspend fun setTheme(mode: ThemeMode) = context.dataStore.edit { it[themeKey] = mode.name }

    suspend fun setPalette(palette: Palette) = context.dataStore.edit { it[paletteKey] = palette.name }

    suspend fun setMaxBrightness(on: Boolean) = context.dataStore.edit { it[brightnessKey] = on }

    suspend fun setAutoUpdate(on: Boolean) = context.dataStore.edit { it[autoUpdateKey] = on }

    suspend fun setUpdateHours(hours: Int) = context.dataStore.edit { it[updateHoursKey] = hours }

    suspend fun setNotifyAllChanges(on: Boolean) = context.dataStore.edit { it[notifyAllKey] = on }

    suspend fun setAppUpdate(on: Boolean) = context.dataStore.edit { it[appUpdateKey] = on }

    /** Replaces every setting at once, as when a backup is restored. */
    suspend fun restore(restored: AppSettings) = context.dataStore.edit {
        it[themeKey] = restored.theme.name
        it[paletteKey] = restored.palette.name
        it[brightnessKey] = restored.maxBrightness
        it[autoUpdateKey] = restored.autoUpdate
        it[updateHoursKey] = restored.updateHours
        it[notifyAllKey] = restored.notifyAllChanges
        it[appUpdateKey] = restored.appUpdate
    }

    /** True the first time it is called for [task]. */
    suspend fun firstRun(task: String): Boolean {
        val key = booleanPreferencesKey("done_$task")
        var first = false
        context.dataStore.edit {
            first = it[key] != true
            it[key] = true
        }
        return first
    }
}

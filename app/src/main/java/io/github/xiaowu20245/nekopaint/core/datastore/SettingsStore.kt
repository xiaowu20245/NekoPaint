package io.github.xiaowu20245.nekopaint.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_settings",
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

class SettingsStore(context: Context) : NekoSettingsPreferences {

    private val dataStore = context.appSettingsDataStore

    val showTempPreviews: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[ShowTempPreviews] ?: false
    }

    val showLivePreview: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[ShowLivePreview] ?: true
    }

    val autoSaveHistoryImages: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[AutoSaveHistoryImages] ?: false
    }

    val themeMode: Flow<ThemeMode> = dataStore.data.map { preferences ->
        val raw = preferences[ThemeModeKey]
        runCatching { ThemeMode.valueOf(raw.orEmpty()) }.getOrDefault(ThemeMode.SYSTEM)
    }

    val dynamicColor: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[DynamicColor] ?: false
    }

    val notifyOnTaskComplete: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[NotifyOnTaskComplete] ?: false
    }

    override val agentModeByDefault: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[AgentModeByDefault] ?: false
    }

    val autoCheckUpdates: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[AutoCheckUpdates] ?: true
    }

    val ignoredUpdateTag: Flow<String?> = dataStore.data.map { preferences ->
        preferences[IgnoredUpdateTag]?.takeIf { it.isNotBlank() }
    }

    val lastUpdateCheckAt: Flow<Long> = dataStore.data.map { preferences ->
        preferences[LastUpdateCheckAt] ?: 0L
    }

    suspend fun setShowTempPreviews(value: Boolean) {
        dataStore.edit { it[ShowTempPreviews] = value }
    }

    suspend fun setShowLivePreview(value: Boolean) {
        dataStore.edit { it[ShowLivePreview] = value }
    }

    suspend fun setAutoSaveHistoryImages(value: Boolean) {
        dataStore.edit { it[AutoSaveHistoryImages] = value }
    }

    suspend fun setThemeMode(value: ThemeMode) {
        dataStore.edit { it[ThemeModeKey] = value.name }
    }

    suspend fun setDynamicColor(value: Boolean) {
        dataStore.edit { it[DynamicColor] = value }
    }

    suspend fun setNotifyOnTaskComplete(value: Boolean) {
        dataStore.edit { it[NotifyOnTaskComplete] = value }
    }

    override suspend fun setAgentModeByDefault(value: Boolean) {
        dataStore.edit { it[AgentModeByDefault] = value }
    }

    suspend fun setAutoCheckUpdates(value: Boolean) {
        dataStore.edit { it[AutoCheckUpdates] = value }
    }

    suspend fun setIgnoredUpdateTag(tag: String?) {
        dataStore.edit { prefs ->
            if (tag.isNullOrBlank()) {
                prefs.remove(IgnoredUpdateTag)
            } else {
                prefs[IgnoredUpdateTag] = tag
            }
        }
    }

    suspend fun setLastUpdateCheckAt(timestampMs: Long) {
        dataStore.edit { it[LastUpdateCheckAt] = timestampMs }
    }

    private companion object {
        val ShowTempPreviews = booleanPreferencesKey("show_temp_previews")
        val ShowLivePreview = booleanPreferencesKey("show_live_preview")
        val AutoSaveHistoryImages = booleanPreferencesKey("auto_save_history_images")
        val ThemeModeKey = stringPreferencesKey("theme_mode")
        val DynamicColor = booleanPreferencesKey("dynamic_color")
        val NotifyOnTaskComplete = booleanPreferencesKey("notify_on_task_complete")
        val AgentModeByDefault = booleanPreferencesKey("agent_mode_by_default")
        val AutoCheckUpdates = booleanPreferencesKey("auto_check_updates")
        val IgnoredUpdateTag = stringPreferencesKey("ignored_update_tag")
        val LastUpdateCheckAt = longPreferencesKey("last_update_check_at")
    }
}

package com.sift.gallery.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sift.gallery.domain.model.DuplicateSensitivity
import com.sift.gallery.domain.model.MediaFilterMode
import com.sift.gallery.domain.model.SortOrder
import com.sift.gallery.domain.model.ThemeMode
import com.sift.gallery.domain.model.UndoDuration
import com.sift.gallery.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.siftDataStore: DataStore<Preferences> by preferencesDataStore(name = "sift_preferences")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val sortOrder = stringPreferencesKey("sort_order")
        val mediaFilterMode = stringPreferencesKey("media_filter_mode")
        val rememberLastPosition = booleanPreferencesKey("remember_last_position")
        val includeScreenshots = booleanPreferencesKey("include_screenshots")
        val includeDownloads = booleanPreferencesKey("include_downloads")
        val includeVideos = booleanPreferencesKey("include_videos")
        val hapticsEnabled = booleanPreferencesKey("haptics_enabled")
        val soundEnabled = booleanPreferencesKey("sound_enabled")
        val reduceAnimations = booleanPreferencesKey("reduce_animations")
        val undoDuration = stringPreferencesKey("undo_duration")
        val scanSimilarDuplicates = booleanPreferencesKey("scan_similar_duplicates")
        val duplicateSensitivity = stringPreferencesKey("duplicate_sensitivity")
        val permissionRequestedOnce = booleanPreferencesKey("permission_requested_once")
        val audioPermissionRequestedOnce = booleanPreferencesKey("audio_permission_requested_once")
        val lastActiveScopeKey = stringPreferencesKey("last_active_scope_key")
        val lastActiveScopeLabel = stringPreferencesKey("last_active_scope_label")
    }

    val preferencesFlow: Flow<UserPreferences> = context.siftDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            UserPreferences(
                themeMode = prefs[Keys.themeMode].toEnumOrDefault(ThemeMode.SYSTEM),
                sortOrder = prefs[Keys.sortOrder].toEnumOrDefault(SortOrder.NEWEST_FIRST),
                mediaFilterMode = prefs[Keys.mediaFilterMode].toEnumOrDefault(MediaFilterMode.BOTH),
                rememberLastPosition = prefs[Keys.rememberLastPosition] ?: true,
                includeScreenshots = prefs[Keys.includeScreenshots] ?: true,
                includeDownloads = prefs[Keys.includeDownloads] ?: true,
                includeVideos = prefs[Keys.includeVideos] ?: true,
                hapticsEnabled = prefs[Keys.hapticsEnabled] ?: true,
                soundEnabled = prefs[Keys.soundEnabled] ?: false,
                reduceAnimations = prefs[Keys.reduceAnimations] ?: false,
                undoDuration = prefs[Keys.undoDuration].toEnumOrDefault(UndoDuration.NORMAL),
                scanSimilarDuplicates = prefs[Keys.scanSimilarDuplicates] ?: true,
                duplicateSensitivity = prefs[Keys.duplicateSensitivity].toEnumOrDefault(DuplicateSensitivity.BALANCED),
                permissionRequestedOnce = prefs[Keys.permissionRequestedOnce] ?: false,
                audioPermissionRequestedOnce = prefs[Keys.audioPermissionRequestedOnce] ?: false,
                lastActiveScopeKey = prefs[Keys.lastActiveScopeKey] ?: "recents",
                lastActiveScopeLabel = prefs[Keys.lastActiveScopeLabel] ?: "Recents"
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.themeMode] = mode.name }
    suspend fun setSortOrder(order: SortOrder) = edit { it[Keys.sortOrder] = order.name }
    suspend fun setMediaFilterMode(mode: MediaFilterMode) = edit { it[Keys.mediaFilterMode] = mode.name }
    suspend fun setRememberLastPosition(enabled: Boolean) = edit { it[Keys.rememberLastPosition] = enabled }
    suspend fun setIncludeScreenshots(enabled: Boolean) = edit { it[Keys.includeScreenshots] = enabled }
    suspend fun setIncludeDownloads(enabled: Boolean) = edit { it[Keys.includeDownloads] = enabled }
    suspend fun setIncludeVideos(enabled: Boolean) = edit { it[Keys.includeVideos] = enabled }
    suspend fun setHapticsEnabled(enabled: Boolean) = edit { it[Keys.hapticsEnabled] = enabled }
    suspend fun setSoundEnabled(enabled: Boolean) = edit { it[Keys.soundEnabled] = enabled }
    suspend fun setReduceAnimations(enabled: Boolean) = edit { it[Keys.reduceAnimations] = enabled }
    suspend fun setUndoDuration(duration: UndoDuration) = edit { it[Keys.undoDuration] = duration.name }
    suspend fun setScanSimilarDuplicates(enabled: Boolean) = edit { it[Keys.scanSimilarDuplicates] = enabled }
    suspend fun setDuplicateSensitivity(sensitivity: DuplicateSensitivity) =
        edit { it[Keys.duplicateSensitivity] = sensitivity.name }
    suspend fun markPermissionRequested() = edit { it[Keys.permissionRequestedOnce] = true }
    suspend fun markAudioPermissionRequested() = edit { it[Keys.audioPermissionRequestedOnce] = true }

    suspend fun setLastActiveScope(key: String, label: String) = edit {
        it[Keys.lastActiveScopeKey] = key
        it[Keys.lastActiveScopeLabel] = label
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.siftDataStore.edit(block)
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOrDefault(default: T): T {
        if (this == null) return default
        return runCatching { enumValueOf<T>(this) }.getOrDefault(default)
    }
}

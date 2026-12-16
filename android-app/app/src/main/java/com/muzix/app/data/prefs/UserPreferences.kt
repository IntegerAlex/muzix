package com.muzix.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * DataStore-backed preferences: the name-only profile and playback settings.
 * No secrets are stored here, so no encryption layer is used.
 */
@Singleton
class UserPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val profileName: Flow<String> = dataStore.data.map { it[Keys.ProfileName] ?: DEFAULT_PROFILE_NAME }
    val autoplay: Flow<Boolean> = dataStore.data.map { it[Keys.Autoplay] ?: true }
    val volume: Flow<Float> = dataStore.data.map { it[Keys.Volume] ?: 1f }
    val cacheCapBytes: Flow<Long> = dataStore.data.map { it[Keys.CacheCapBytes] ?: DEFAULT_CACHE_CAP_BYTES }
    val prefetchOnCellular: Flow<Boolean> = dataStore.data.map { it[Keys.PrefetchOnCellular] ?: false }
    val lastTab: Flow<String> = dataStore.data.map { it[Keys.LastTab] ?: DEFAULT_TAB }

    /** Learned ranking weights, persisted so Home adapts across launches. */
    val rankerWeights: Flow<DoubleArray> = dataStore.data.map { prefs ->
        prefs[Keys.RankerWeights]
            ?.split(',')
            ?.mapNotNull { it.toDoubleOrNull() }
            ?.toDoubleArray()
            ?: DoubleArray(0)
    }

    suspend fun setProfileName(name: String) = dataStore.edit { it[Keys.ProfileName] = name }
    suspend fun setAutoplay(enabled: Boolean) = dataStore.edit { it[Keys.Autoplay] = enabled }
    suspend fun setVolume(volume: Float) = dataStore.edit { it[Keys.Volume] = volume.coerceIn(0f, 1f) }
    suspend fun setCacheCapBytes(bytes: Long) = dataStore.edit { it[Keys.CacheCapBytes] = bytes.coerceAtLeast(0L) }
    suspend fun setPrefetchOnCellular(enabled: Boolean) = dataStore.edit { it[Keys.PrefetchOnCellular] = enabled }
    suspend fun setLastTab(route: String) = dataStore.edit { it[Keys.LastTab] = route }

    suspend fun setRankerWeights(weights: DoubleArray) = dataStore.edit {
        it[Keys.RankerWeights] = weights.joinToString(",")
    }

    private object Keys {
        val ProfileName = stringPreferencesKey("profile_name")
        val Autoplay = booleanPreferencesKey("autoplay")
        val Volume = floatPreferencesKey("volume")
        val CacheCapBytes = longPreferencesKey("cache_cap_bytes")
        val PrefetchOnCellular = booleanPreferencesKey("prefetch_on_cellular")
        val LastTab = stringPreferencesKey("last_tab")
        val RankerWeights = stringPreferencesKey("ranker_weights")
    }

    companion object {
        const val DEFAULT_PROFILE_NAME = "Listener"
        const val DEFAULT_TAB = "home"
        const val DEFAULT_CACHE_CAP_BYTES = 2L * 1024 * 1024 * 1024 // 2 GB
    }
}

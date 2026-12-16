package com.muzix.app.data.repository

import com.muzix.app.data.db.AudioCacheDao
import com.muzix.app.data.prefs.UserPreferences
import kotlinx.coroutines.flow.Flow

/**
 * The name-only profile: a display name in DataStore and the size of the audio cache.
 * There are no accounts and no secrets, so there is nothing to sign out of.
 */
class ProfileRepository(
    private val prefs: UserPreferences,
    private val cache: AudioCacheDao,
) {

    val name: Flow<String> = prefs.profileName

    /** Bytes currently held by the audio cache. */
    fun cacheBytes(): Flow<Long> = cache.observeTotalBytes()

    /** A blank name falls back to the default instead of leaving an empty header. */
    suspend fun setName(name: String) {
        prefs.setProfileName(name.trim().ifEmpty { UserPreferences.DEFAULT_PROFILE_NAME })
    }
}

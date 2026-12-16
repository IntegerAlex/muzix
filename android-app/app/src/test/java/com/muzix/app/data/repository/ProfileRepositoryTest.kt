package com.muzix.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.emptyPreferences
import com.muzix.app.data.db.MuzixDatabase
import com.muzix.app.data.prefs.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileRepositoryTest {

    private lateinit var db: MuzixDatabase
    private lateinit var repository: ProfileRepository

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        repository = ProfileRepository(
            prefs = UserPreferences(InMemoryDataStore(emptyPreferences())),
            cache = db.audioCacheDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `name round-trips through preferences`() = runTest {
        assertEquals("Listener", repository.name.first())

        repository.setName("  Ada Lovelace  ")
        assertEquals("Ada Lovelace", repository.name.first())

        // A blank name falls back to the default instead of an empty header.
        repository.setName("   ")
        assertEquals("Listener", repository.name.first())
    }

    @Test
    fun `cache bytes follow the audio cache`() = runTest {
        assertEquals(0L, repository.cacheBytes().first())

        db.audioCacheDao().upsert(cacheEntry("a", bytes = 100))
        db.audioCacheDao().upsert(cacheEntry("b", bytes = 250))

        assertEquals(350L, repository.cacheBytes().first())
    }
}

/** Minimal in-memory [DataStore] so preference mapping is tested without file IO. */
private class InMemoryDataStore<T>(initial: T) : DataStore<T> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<T> = state
    override suspend fun updateData(transform: suspend (t: T) -> T): T =
        transform(state.value).also { state.value = it }
}

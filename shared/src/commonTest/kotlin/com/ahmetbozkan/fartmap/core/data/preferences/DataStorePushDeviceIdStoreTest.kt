package com.ahmetbozkan.fartmap.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataStorePushDeviceIdStoreTest {
    private val logger = Logger(emptyList())

    private fun newStore() = DataStorePreferencesRepository.createStore(
        (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "fartmap-test-${Random.nextLong()}.preferences_pb").toString(),
    )

    private suspend fun DataStorePushDeviceIdStore.stored() = assertIs<AppResult.Success<String?>>(current()).value

    @Test
    fun theIdIsCreatedOnceAndReplacedAfterSignOut() = runTest {
        val store = newStore()
        val ids = DataStorePushDeviceIdStore(store, logger)
        assertNull(ids.stored())

        val first = assertNotNull(ids.getOrCreate())
        assertEquals(first, ids.getOrCreate())
        assertEquals(first, ids.stored())

        DataStorePreferencesRepository(store, logger).clearUserScoped()

        assertNull(ids.stored())
        assertNotEquals(first, ids.getOrCreate())
    }

    @Test
    fun theRotationMarkIsSetClearedAndSurvivesSignOut() = runTest {
        val store = newStore()
        val ids = DataStorePushDeviceIdStore(store, logger)
        assertFalse(ids.isRotationPending())

        ids.setRotationPending(true)
        ids.getOrCreate()
        DataStorePreferencesRepository(store, logger).clearUserScoped()

        assertNull(ids.stored())
        assertTrue(ids.isRotationPending())
        ids.setRotationPending(false)
        assertFalse(ids.isRotationPending())
    }

    @Test
    fun aBrokenStoreReadsAsNotPendingAndLogs() = runTest {
        val logs = mutableListOf<LogRecord>()
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("corrupt") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val ids = DataStorePushDeviceIdStore(broken, Logger(listOf(LogSink { logs += it })))

        assertFalse(ids.isRotationPending())
        assertIs<AppResult.Failure>(ids.setRotationPending(true))
        assertEquals(listOf("preferences_failed", "preferences_failed"), logs.map { it.eventName })
    }
}

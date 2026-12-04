package com.ahmetbozkan.fartmap.core.data.preferences

import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
}

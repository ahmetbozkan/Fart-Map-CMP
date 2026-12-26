package com.ahmetbozkan.fartmap.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs against a real DataStore file in the temp directory (one file per test). */
class DataStorePreferencesRepositoryTest {
    private val logger = Logger(emptyList())

    private fun newStore() = DataStorePreferencesRepository.createStore(
        (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "fartmap-test-${Random.nextLong()}.preferences_pb").toString(),
    )

    @Test
    fun firstOpenIsTrueExactlyOnce() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertTrue(repo.consumeFirstOpen())
        assertFalse(repo.consumeFirstOpen())
        assertFalse(repo.consumeFirstOpen())
    }

    @Test
    fun linkNudgeIsTrueOnceAndResetBySignOutClearing() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertTrue(repo.consumeAccountLinkNudge())
        assertFalse(repo.consumeAccountLinkNudge())

        repo.clearUserScoped()

        assertTrue(repo.consumeAccountLinkNudge())
    }

    @Test
    fun notificationPromptIsTrueExactlyOnce() = runTest {
        val marker = DataStoreNotificationPromptMarker(newStore(), logger)
        assertTrue(marker.consume())
        assertFalse(marker.consume())
    }

    @Test
    fun signOutClearingKeepsTheNotificationPromptSpent() = runTest {
        val store = newStore()
        val marker = DataStoreNotificationPromptMarker(store, logger)
        assertTrue(marker.consume())

        DataStorePreferencesRepository(store, logger).clearUserScoped()

        assertFalse(marker.consume())
    }

    @Test
    fun aStorageErrorReadsAsNotShowingTheNudgeAndLogs() = runTest {
        val logs = mutableListOf<LogRecord>()
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = emptyFlow()
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val repo = DataStorePreferencesRepository(broken, Logger(listOf(LogSink { logs += it })))

        assertFalse(repo.consumeAccountLinkNudge())
        assertEquals(1, logs.size)
    }

    @Test
    fun aStorageErrorReadsAsNotShowingTheNotificationPromptAndLogs() = runTest {
        val logs = mutableListOf<LogRecord>()
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = emptyFlow()
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val marker = DataStoreNotificationPromptMarker(broken, Logger(listOf(LogSink { logs += it })))

        assertFalse(marker.consume())
        assertEquals(1, logs.size)
    }

    @Test
    fun visibilityRoundTripsAndUnknownStoredValueReadsPrivate() = runTest {
        val store = newStore()
        val repo = DataStorePreferencesRepository(store, logger)
        assertNull(repo.lastVisibilityMode())

        repo.setLastVisibilityMode(VisibilityMode.FOLLOWERS)
        assertEquals(VisibilityMode.FOLLOWERS, repo.lastVisibilityMode())

        store.edit { it[stringPreferencesKey("last_visibility_mode")] = "EVERYONE" }
        assertEquals(VisibilityMode.PRIVATE, repo.lastVisibilityMode())
    }

    @Test
    fun mapFilterDefaultsToEveryoneRoundTripsAndSurvivesSignOutClearing() = runTest {
        val store = newStore()
        val repo = DataStorePreferencesRepository(store, logger)
        assertEquals(MapFilter.EVERYONE, repo.mapFilter())

        repo.setMapFilter(MapFilter.MINE)
        assertEquals(MapFilter.MINE, repo.mapFilter())

        repo.clearUserScoped()
        assertEquals(MapFilter.MINE, repo.mapFilter(), "the filter is device-scoped")

        store.edit { it[stringPreferencesKey("map_filter_last_selected")] = "FRIENDS" }
        assertEquals(MapFilter.EVERYONE, repo.mapFilter(), "an unknown stored value reads as EVERYONE")
    }

    @Test
    fun feedSegmentIsNullUntilSetRoundTripsAndIsClearedOnSignOut() = runTest {
        val store = newStore()
        val repo = DataStorePreferencesRepository(store, logger)
        assertNull(repo.feedSegment())

        assertEquals(AppResult.Success(Unit), repo.setFeedSegment(FeedSegment.FOLLOWING))
        assertEquals(FeedSegment.FOLLOWING, repo.feedSegment())

        repo.clearUserScoped()
        assertNull(repo.feedSegment(), "the segment is user-scoped")

        store.edit { it[stringPreferencesKey("feed_segment_last_selected")] = "EVERYONE" }
        assertNull(repo.feedSegment(), "an unknown stored value reads as never set")
    }

    @Test
    fun markerSoundsDefaultOnRoundTripAndSurviveSignOutClearing() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertTrue(repo.playMarkerSounds.first())

        assertEquals(AppResult.Success(Unit), repo.setPlayMarkerSounds(false))
        assertFalse(repo.playMarkerSounds.first())

        repo.clearUserScoped()
        assertFalse(repo.playMarkerSounds.first(), "the sound toggle is device-scoped")

        repo.setPlayMarkerSounds(true)
        assertTrue(repo.playMarkerSounds.first())
    }

    @Test
    fun aStorageErrorReadsMarkerSoundsAsOnAndAFailedSaveIsATypedFailure() = runTest {
        val logs = mutableListOf<LogRecord>()
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("corrupt") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val repo = DataStorePreferencesRepository(broken, Logger(listOf(LogSink { logs += it })))

        assertTrue(repo.playMarkerSounds.first())
        assertTrue(repo.setPlayMarkerSounds(false) is AppResult.Failure)
        assertEquals(listOf("read_marker_sounds", "write_marker_sounds"), logs.map { it.operation })
    }

    @Test
    fun telemetryConsentDefaultsUndecidedRoundTripsAndSurvivesSignOutClearing() = runTest {
        val store = newStore()
        val repo = DataStorePreferencesRepository(store, logger)
        assertEquals(TelemetryConsent.UNDECIDED, repo.telemetryConsent.first())

        assertEquals(AppResult.Success(Unit), repo.setTelemetryConsent(true))
        assertEquals(TelemetryConsent.GRANTED, repo.telemetryConsent.first())

        repo.setTelemetryConsent(false)
        repo.clearUserScoped()
        assertEquals(TelemetryConsent.DENIED, repo.telemetryConsent.first(), "the consent is device-scoped")

        store.edit { it[stringPreferencesKey("telemetry_consent")] = "maybe" }
        assertEquals(TelemetryConsent.UNDECIDED, repo.telemetryConsent.first(), "an unknown stored value is UNDECIDED")
    }

    @Test
    fun aStorageErrorReadsConsentAsUnavailableAndAFailedSaveIsATypedFailure() = runTest {
        val logs = mutableListOf<LogRecord>()
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("corrupt") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val repo = DataStorePreferencesRepository(broken, Logger(listOf(LogSink { logs += it })))

        assertEquals(TelemetryConsent.UNAVAILABLE, repo.telemetryConsent.first())
        assertTrue(repo.setTelemetryConsent(true) is AppResult.Failure)
        assertEquals(listOf("read_telemetry_consent", "write_telemetry_consent"), logs.map { it.operation })
    }

    @Test
    fun localResetPendingDefaultsOffRoundTripsAndSurvivesSignOutClearing() = runTest {
        val store = newStore()
        val repo = DataStorePreferencesRepository(store, logger)
        val marker = DataStoreLocalResetMarker(store, logger)
        assertFalse(marker.pending.first())

        assertEquals(AppResult.Success(Unit), marker.setPending(true))
        repo.clearUserScoped()
        assertTrue(marker.pending.first(), "the mark is device-scoped: it outlives the sign-out it belongs to")

        marker.setPending(false)
        assertFalse(marker.pending.first())
    }

    @Test
    fun aStorageErrorReadsTheResetAsPendingAndAFailedSaveIsATypedFailure() = runTest {
        val logs = mutableListOf<LogRecord>()
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("corrupt") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val marker = DataStoreLocalResetMarker(broken, Logger(listOf(LogSink { logs += it })))

        assertTrue(marker.pending.first())
        assertTrue(marker.setPending(true) is AppResult.Failure)
        assertEquals(listOf("read_local_reset_pending", "write_local_reset_pending"), logs.map { it.operation })
    }

    @Test
    fun theAgeQuestionIsAskedOnceAndSurvivesSignOutClearing() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertTrue(repo.consumeAgeQuestion())
        repo.clearUserScoped()
        assertFalse(repo.consumeAgeQuestion())
    }

    @Test
    fun theFirstMapVisitAndTheHintCountOncePerInstallAlsoAcrossSignOut() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertTrue(repo.isMapHintDue())
        assertTrue(repo.consumeFirstMapVisit())
        repo.setMapHintShown()
        repo.clearUserScoped()
        assertFalse(repo.isMapHintDue())
        assertFalse(repo.consumeFirstMapVisit())
    }

    @Test
    fun ageGateBlockIsRememberedAndSurvivesSignOutClearing() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertFalse(repo.ageGateBlocked.first())
        repo.blockAgeGate()
        repo.clearUserScoped()
        assertTrue(repo.ageGateBlocked.first())
    }

    @Test
    fun clearUserScopedKeepsDeviceKeys() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        repo.consumeFirstOpen()
        repo.setLastVisibilityMode(VisibilityMode.PUBLIC)

        repo.clearUserScoped()

        assertNull(repo.lastVisibilityMode())
        assertFalse(repo.consumeFirstOpen())
    }

    @Test
    fun theStarterOfferIsDueOnceAfterTheFirstLogLineAndResetBySignOutClearing() = runTest {
        val repo = DataStorePreferencesRepository(newStore(), logger)
        assertFalse(repo.isStarterPackOfferDue())
        assertFalse(repo.consumeStarterPackOffer(), "not before the first log's card")

        repo.consumeFirstLogLine()
        assertTrue(repo.isStarterPackOfferDue(), "asking too early spent nothing")
        assertTrue(repo.consumeStarterPackOffer())
        assertFalse(repo.isStarterPackOfferDue())
        assertFalse(repo.consumeStarterPackOffer())

        repo.clearUserScoped()
        assertFalse(repo.isStarterPackOfferDue(), "the next user logs first")
        repo.consumeFirstLogLine()
        assertTrue(repo.isStarterPackOfferDue())
    }
}

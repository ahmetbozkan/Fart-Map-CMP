package com.ahmetbozkan.fartmap.feature.social

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Geohash
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.feature.social.presentation.SocialAction
import com.ahmetbozkan.fartmap.feature.social.presentation.SocialEvent
import com.ahmetbozkan.fartmap.feature.social.presentation.SocialPhase
import com.ahmetbozkan.fartmap.feature.social.presentation.SocialState
import com.ahmetbozkan.fartmap.feature.social.presentation.SocialViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The Social tab's ViewModel (STORY-01-07-07, acceptance 1, 2, 4-9). */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class SocialViewModelTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
    }
    private val repository = FakeMapFartRepository()
    private val sessions = InMemorySessionRepository(
        SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT),
    )
    private val location = FakeLocationProvider()
    private val lastCamera = LastMapCamera()
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SocialViewModel(
        visibleFarts = ObserveVisibleMapFarts(repository, FakeSafetyRepository()),
        sessions = sessions,
        location = location,
        lastCamera = lastCamera,
        analytics = AnalyticsTracker { tracked += it },
        clock = clock,
    )

    private fun TestScope.events(vm: SocialViewModel): List<SocialEvent> {
        val events = mutableListOf<SocialEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun fart(
        id: String,
        author: String = "other",
        lat: Double = 41.01,
        lng: Double = 28.98,
        sound: String? = null,
    ) = MapFart(
        id = id,
        authorUid = author,
        lat = lat,
        lng = lng,
        flavorLevel = 3,
        timestampEpochMs = NOW - 60_000,
        visibility = VisibilityMode.PUBLIC,
        soundId = sound,
    )

    private fun cellsOf(lat: Double, lng: Double) = Geohash.neighbourhood(Geohash.encode(lat, lng))

    private suspend fun loaded(vararg farts: MapFart, cache: Boolean = false, truncated: Boolean = false) =
        repository.emitNearby(MapFartsUpdate.Loaded(farts.toList(), isFromCache = cache, isTruncated = truncated))

    @Test
    fun grantedUsesTheLastKnownFix() = runTest {
        location.status = LocationPermission.GRANTED
        location.lastKnown = DeviceLocation(41.05, 29.02)

        viewModel()

        val query = repository.nearbyQueries.single()
        assertEquals(cellsOf(41.05, 29.02), query.cells)
        assertEquals(20, query.limit)
        assertEquals(0, location.requests)
    }

    @Test
    fun grantedWithoutACachedFixUsesTheCurrentLocation() = runTest {
        location.status = LocationPermission.GRANTED
        location.lastKnown = null
        location.lookup = LocationLookup.Found(DeviceLocation(40.5, 29.5))

        viewModel()

        assertEquals(cellsOf(40.5, 29.5), repository.nearbyQueries.single().cells)
    }

    @Test
    fun notGrantedUsesTheMapsLastCamera() = runTest {
        location.status = LocationPermission.DENIED
        lastCamera.update(MapCamera(40.0, 30.0, 12f))

        viewModel()

        assertEquals(cellsOf(40.0, 30.0), repository.nearbyQueries.single().cells)
        assertEquals(0, location.requests)
    }

    @Test
    fun noCameraFallsBackToTheDefault() = runTest {
        location.status = LocationPermission.NOT_DETERMINED

        viewModel()

        val default = MapCamera.DEFAULT
        assertEquals(cellsOf(default.lat, default.lng), repository.nearbyQueries.single().cells)
        assertEquals(0, location.requests)
    }

    @Test
    fun loadedWithFartsIsContentInOrder() = runTest {
        val vm = viewModel()
        assertEquals(SocialPhase.LOADING, vm.state.value.phase)

        loaded(fart("a"), fart("b"))

        assertEquals(SocialPhase.CONTENT, vm.state.value.phase)
        assertEquals(listOf("a", "b"), vm.state.value.farts.map { it.id })
    }

    @Test
    fun loadedEmptyIsEmpty() = runTest {
        val vm = viewModel()

        loaded()

        assertEquals(SocialPhase.EMPTY, vm.state.value.phase)
    }

    @Test
    fun fromCacheSetsTheOfflineFlag() = runTest {
        val vm = viewModel()

        loaded(fart("a"), cache = true)
        assertTrue(vm.state.value.isFromCache)

        loaded(cache = true)
        assertEquals(SocialPhase.EMPTY, vm.state.value.phase)
        assertTrue(vm.state.value.isFromCache)
    }

    @Test
    fun failureIsErrorAndRetryResubscribesWithTheSameQuery() = runTest {
        val vm = viewModel()

        repository.emitNearby(MapFartsUpdate.Failed(AppError.NetworkUnavailable))
        assertEquals(SocialPhase.ERROR, vm.state.value.phase)
        assertEquals(AppError.NetworkUnavailable, vm.state.value.error)

        vm.onAction(SocialAction.Retry)

        assertEquals(SocialPhase.LOADING, vm.state.value.phase)
        assertEquals(2, repository.nearbyQueries.size)
        assertEquals(repository.nearbyQueries[0], repository.nearbyQueries[1])
    }

    @Test
    fun loadMoreGrowsTheLimitOnlyWhenThereIsMore() = runTest {
        val vm = viewModel()
        loaded(fart("a"), truncated = true)
        assertTrue(vm.state.value.hasMore)

        vm.onAction(SocialAction.LoadMore)

        assertEquals(40, repository.nearbyQueries.last().limit)
        assertEquals(repository.nearbyQueries[0].cells, repository.nearbyQueries.last().cells)
        assertTrue(vm.state.value.isLoadingMore)

        loaded(fart("a"), fart("b"))
        assertFalse(vm.state.value.isLoadingMore)
        assertFalse(vm.state.value.hasMore)

        val queries = repository.nearbyQueries.size
        vm.onAction(SocialAction.LoadMore)
        assertEquals(queries, repository.nearbyQueries.size)
    }

    @Test
    fun aShortCachedAnswerKeepsLoadMore() = runTest {
        val vm = viewModel()
        loaded(fart("a"), truncated = true)
        vm.onAction(SocialAction.LoadMore)

        loaded(fart("a"), cache = true)
        assertTrue(vm.state.value.hasMore)

        loaded(fart("a"), fart("b"))
        assertFalse(vm.state.value.hasMore)
    }

    @Test
    fun aFullyFilteredPageLoadsOlderFarts() = runTest {
        val vm = viewModel()

        loaded(truncated = true)

        assertEquals(40, repository.nearbyQueries.last().limit)
        assertEquals(SocialPhase.LOADING, vm.state.value.phase)

        loaded(cache = true)
        assertEquals(SocialPhase.LOADING, vm.state.value.phase)

        loaded(fart("a"))
        assertEquals(SocialPhase.CONTENT, vm.state.value.phase)
    }

    @Test
    fun aHangingFixFallsBackToTheCamera() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        location.status = LocationPermission.GRANTED
        location.lookupGate = CompletableDeferred()
        lastCamera.update(MapCamera(40.0, 30.0, 12f))
        viewModel()

        advanceUntilIdle()

        assertEquals(cellsOf(40.0, 30.0), repository.nearbyQueries.single().cells)
    }

    @Test
    fun theLimitStopsAtOneHundred() = runTest {
        val vm = viewModel()
        repeat(4) {
            loaded(fart("a"), truncated = true)
            vm.onAction(SocialAction.LoadMore)
        }
        assertEquals(SocialState.MAX_LIMIT, repository.nearbyQueries.last().limit)

        loaded(fart("a"), truncated = true)

        assertFalse(vm.state.value.hasMore)
    }

    @Test
    fun refreshReResolvesTheCentreAndStartsAtPageOne() = runTest {
        val vm = viewModel()
        loaded(fart("a"), truncated = true)
        vm.onAction(SocialAction.LoadMore)
        assertEquals(40, repository.nearbyQueries.last().limit)
        lastCamera.update(MapCamera(40.0, 30.0, 12f))

        vm.onAction(SocialAction.Refresh)

        assertEquals(20, repository.nearbyQueries.last().limit)
        assertEquals(cellsOf(40.0, 30.0), repository.nearbyQueries.last().cells)
        loaded(fart("a"))
        assertFalse(vm.state.value.isRefreshing)
    }

    @Test
    fun noQueryWithoutASession() = runTest {
        sessions.set(SessionState.SignedOut)

        viewModel()

        assertTrue(repository.nearbyQueries.isEmpty())
    }

    @Test
    fun aNewUserStartsClean() = runTest {
        val vm = viewModel()
        loaded(fart("a"))
        assertEquals(SocialPhase.CONTENT, vm.state.value.phase)

        sessions.set(SessionState.Active("you", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))

        assertEquals(SocialPhase.LOADING, vm.state.value.phase)
        assertTrue(vm.state.value.farts.isEmpty())
        assertEquals("you", vm.state.value.uid)
        assertEquals(2, repository.nearbyQueries.size)
    }

    @Test
    fun cardTapOpensTheSheetAndTracksSocialTab() = runTest {
        val vm = viewModel()
        loaded(fart("a"), fart("mine", author = "me"))

        vm.onAction(SocialAction.CardTapped("a"))
        vm.onAction(SocialAction.CardTapped("mine"))

        assertEquals("mine", vm.state.value.selectedFart?.id)
        val opened = tracked.filterIsInstance<AnalyticsEvent.MarkerOpened>()
        assertEquals(listOf(false, true), opened.map { it.params["is_own"] })
        assertTrue(opened.all { it.params["source"] == "social_tab" })
    }

    @Test
    fun unknownCardIsIgnored() = runTest {
        val vm = viewModel()
        loaded(fart("a"))

        vm.onAction(SocialAction.CardTapped("nope"))

        assertNull(vm.state.value.selectedFart)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun aFartLeavingTheListClosesItsSheetAndDialog() = runTest {
        val vm = viewModel()
        loaded(fart("mine", author = "me"), fart("b"))
        vm.onAction(SocialAction.CardTapped("mine"))
        vm.onAction(SocialAction.RequestDeleteFromDetail)
        assertEquals("mine", vm.state.value.pendingDeleteId)

        loaded(fart("b"))

        assertNull(vm.state.value.selectedFart)
        assertNull(vm.state.value.pendingDeleteId)
    }

    @Test
    fun deleteOnlyForOwnAndConfirmSendsTheEvent() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(fart("other"), fart("mine", author = "me"))

        vm.onAction(SocialAction.CardTapped("other"))
        vm.onAction(SocialAction.RequestDeleteFromDetail)
        assertNull(vm.state.value.pendingDeleteId)

        vm.onAction(SocialAction.CardTapped("mine"))
        vm.onAction(SocialAction.RequestDeleteFromDetail)
        assertEquals("mine", vm.state.value.pendingDeleteId)
        vm.onAction(SocialAction.ConfirmDelete)

        assertNull(vm.state.value.pendingDeleteId)
        assertNull(vm.state.value.selectedFart)
        assertEquals(listOf<SocialEvent>(SocialEvent.DeleteFart("mine")), events)
    }

    @Test
    fun playSoundOnlyForABundledSound() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(fart("loud", sound = "sound_free_thunder"), fart("paid", sound = "sound_paid_tuba"), fart("quiet"))

        vm.onAction(SocialAction.PlaySoundTapped)
        vm.onAction(SocialAction.CardTapped("paid"))
        vm.onAction(SocialAction.PlaySoundTapped)
        vm.onAction(SocialAction.CardTapped("quiet"))
        vm.onAction(SocialAction.PlaySoundTapped)
        assertTrue(events.isEmpty())

        vm.onAction(SocialAction.CardTapped("loud"))
        vm.onAction(SocialAction.PlaySoundTapped)

        assertEquals(listOf<SocialEvent>(SocialEvent.PlaySound("sound_free_thunder")), events)
        assertEquals(
            listOf(AnalyticsEvent.SoundPlayed(AnalyticsEvent.SoundTrigger.BUTTON, isPaid = false)),
            tracked.filterIsInstance<AnalyticsEvent.SoundPlayed>(),
        )
    }

    @Test
    fun reachingFullHeightIsTrackedForTheOpenFart() = runTest {
        val vm = viewModel()
        loaded(fart("loud", sound = "sound_free_thunder"))

        vm.onAction(SocialAction.SheetExpanded)
        vm.onAction(SocialAction.CardTapped("loud"))
        vm.onAction(SocialAction.SheetExpanded)

        assertEquals(
            listOf(AnalyticsEvent.FartExpanded(isOwn = false, isOfficial = false)),
            tracked.filterIsInstance<AnalyticsEvent.FartExpanded>(),
        )
    }

    @Test
    fun viewOnMapSendsTheFartsCameraAtStreetZoom() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(fart("a", lat = 41.02, lng = 28.99))

        vm.onAction(SocialAction.ViewOnMap("a"))
        vm.onAction(SocialAction.ViewOnMap("nope"))

        val expected = SocialEvent.OpenOnMap(MapCamera(41.02, 28.99, MapCamera.STREET_ZOOM))
        assertEquals(listOf<SocialEvent>(expected), events)
    }

    @Test
    fun logCtaUsesTheResolvedCentre() = runTest {
        lastCamera.update(MapCamera(40.0, 30.0, 12f))
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(SocialAction.LogFartTapped)

        assertEquals(listOf<SocialEvent>(SocialEvent.OpenLogFart(MapCamera(40.0, 30.0, 12f))), events)
    }

    private companion object {
        const val NOW = 1_764_000_000_000L
    }
}

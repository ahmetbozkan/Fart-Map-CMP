package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRegionCountRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/** Explore-map chunk 5 (`screens/nearby-carousel.md`): a card tap flies to the fart and opens it. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MapViewModelCarouselTest {
    private val now = 1_764_000_000_000L
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(now)
    }
    private val istanbul = MapViewport(south = 40.92, west = 28.80, north = 41.10, east = 29.15)
    private val city = MapCamera(41.0, 29.0, 12f)

    private val farts = FakeMapFartRepository()
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = MapViewModel(
        visibleFarts = ObserveVisibleMapFarts(farts, FakeSafetyRepository()),
        sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)),
        preferences = FakePreferencesRepository(),
        analytics = AnalyticsTracker { tracked += it },
        location = FakeLocationProvider(),
        clock = clock,
        regionCounts = FakeRegionCountRepository(),
        userStats = FakeUserStatsRepository(),
        profiles = FakeProfileRepository(),
    )

    private fun fart(id: String, lat: Double, lng: Double, author: String = "other") =
        MapFart(id, author, lat, lng, 3, now - 7_200_000, VisibilityMode.PUBLIC)

    private fun TestScope.events(vm: MapViewModel): List<MapEvent> {
        val events = mutableListOf<MapEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private suspend fun loaded(vararg list: MapFart): MapViewModel {
        val vm = viewModel()
        vm.onAction(MapAction.CameraIdle(istanbul, city))
        farts.emit(MapFartsUpdate.Loaded(list.toList(), isFromCache = false))
        return vm
    }

    @Test
    fun aCardTapFliesToTheFartAtStreetZoomAndOpensIt() = runTest {
        val vm = loaded(fart("a", 41.01, 29.02), fart("b", 41.03, 29.05))
        val events = events(vm)
        assertTrue(vm.state.value.showCarousel)

        vm.onAction(MapAction.CarouselCardTapped("b"))

        assertEquals(MapEvent.MoveCamera(MapCamera(41.03, 29.05, MapCamera.STREET_ZOOM)), events.single())
        assertEquals("b", vm.state.value.selectedFart?.id)
        assertFalse(vm.state.value.showCarousel)
        assertEquals(
            AnalyticsEvent.MarkerOpened(isOwn = false, source = AnalyticsEvent.MarkerSource.CAROUSEL),
            tracked.filterIsInstance<AnalyticsEvent.MarkerOpened>().single(),
        )
    }

    @Test
    fun aCardTapNeverZoomsOut() = runTest {
        val vm = viewModel()
        val close = MapCamera(41.0, 29.0, 17f)
        vm.onAction(MapAction.CameraIdle(istanbul, close))
        farts.emit(MapFartsUpdate.Loaded(listOf(fart("a", 41.0, 29.0)), isFromCache = false))
        val events = events(vm)

        vm.onAction(MapAction.CarouselCardTapped("a"))

        assertEquals(MapEvent.MoveCamera(MapCamera(41.0, 29.0, 17f)), events.single())
    }

    @Test
    fun aCardForTheUsersOwnFartIsTrackedAsOwn() = runTest {
        val vm = loaded(fart("mine", 41.01, 29.02, author = "me"))

        vm.onAction(MapAction.CarouselCardTapped("mine"))

        assertEquals(true, tracked.filterIsInstance<AnalyticsEvent.MarkerOpened>().single().isOwn)
    }

    @Test
    fun aCardWhoseFartLeftTheMapIsIgnored() = runTest {
        val vm = loaded(fart("a", 41.01, 29.02))
        val events = events(vm)

        vm.onAction(MapAction.CarouselCardTapped("gone"))

        assertTrue(events.isEmpty())
        assertNull(vm.state.value.selectedFart)
        assertTrue(tracked.none { it is AnalyticsEvent.MarkerOpened })
    }

    @Test
    fun closingTheSheetBringsTheCarouselBack() = runTest {
        val vm = loaded(fart("a", 41.01, 29.02))
        vm.onAction(MapAction.CarouselCardTapped("a"))

        vm.onAction(MapAction.DetailDismissed)

        assertTrue(vm.state.value.showCarousel)
    }

    @Test
    fun aTapOnTheMapClosesTheOpenFart() = runTest {
        val vm = loaded(fart("a", 41.01, 29.02))
        vm.onAction(MapAction.CarouselCardTapped("a"))

        vm.onAction(MapAction.MapTapped)

        assertNull(vm.state.value.selectedFart)
        assertNull(vm.state.value.selectedMarkerId)
        assertTrue(vm.state.value.showCarousel)
    }

    @Test
    fun aTapOnTheMapWithNothingOpenChangesNothing() = runTest {
        val vm = loaded(fart("a", 41.01, 29.02))
        val before = vm.state.value
        val events = events(vm)

        vm.onAction(MapAction.MapTapped)

        assertEquals(before, vm.state.value)
        assertTrue(events.isEmpty())
    }
}

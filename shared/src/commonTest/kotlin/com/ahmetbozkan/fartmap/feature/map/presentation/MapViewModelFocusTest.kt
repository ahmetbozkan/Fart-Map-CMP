package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapSource
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRegionCountRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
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
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The map's side of the Social tab: "View on Map" focuses a fart (STORY-01-07-07). */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MapViewModelFocusTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_764_000_000_000L)
    }
    private val viewport = MapViewport(south = 40.92, west = 28.80, north = 41.10, east = 29.15)
    private val camera = MapCamera(lat = 41.0, lng = 29.0, zoom = 12f)
    private val target = MapCamera(lat = 41.05, lng = 29.05, zoom = MapCamera.STREET_ZOOM)
    private val repository = FakeMapFartRepository()
    private val follows = FakeFollowRepository()
    private val preferences = FakePreferencesRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val regionCounts = FakeRegionCountRepository()
    private val userStats = FakeUserStatsRepository()
    private val profiles = FakeProfileRepository()

    private fun viewModel() = MapViewModel(
        visibleFarts = ObserveVisibleMapFarts(repository, FakeSafetyRepository()),
        sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)),
        preferences = preferences,
        analytics = AnalyticsTracker { },
        location = FakeLocationProvider(),
        clock = clock,
        regionCounts = regionCounts,
        userStats = userStats,
        profiles = profiles,
        follows = follows,
    )

    private fun TestScope.events(vm: MapViewModel): List<MapEvent> {
        val events = mutableListOf<MapEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    @Test
    fun focusMovesTheMapAndSwitchesMineToEveryoneWithoutSaving() = runTest {
        preferences.savedMapFilter = MapFilter.MINE
        val vm = viewModel()
        val events = events(vm)
        vm.onAction(MapAction.CameraIdle(viewport, camera))

        vm.onAction(MapAction.FocusFart(target))

        assertEquals(listOf<MapEvent>(MapEvent.MoveCamera(target)), events)
        assertEquals(MapFilter.EVERYONE, vm.state.value.filter)
        vm.onAction(MapAction.CameraIdle(viewport, target))
        assertEquals(MapSource.Public, repository.queries.last().source)
        assertEquals(0, preferences.mapFilterWrites)
    }

    @Test
    fun focusFromFollowersSwitchesToEveryone() = runTest {
        val vm = viewModel()
        vm.onAction(MapAction.FilterSelected(MapFilter.FOLLOWERS))

        vm.onAction(MapAction.FocusFart(target))

        assertEquals(MapFilter.EVERYONE, vm.state.value.filter)
    }

    @Test
    fun focusUnderEveryoneKeepsTheFilter() = runTest {
        preferences.savedMapFilter = MapFilter.EVERYONE
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(MapAction.FocusFart(target))

        assertEquals(MapFilter.EVERYONE, vm.state.value.filter)
        assertEquals(listOf<MapEvent>(MapEvent.MoveCamera(target)), events)
    }
}

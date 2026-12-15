package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.MapSource
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The map's side of quick log (STORY-01-04-02, acceptance 9). */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MapViewModelLogTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_764_000_000_000L)
    }
    private val viewport = MapViewport(south = 40.92, west = 28.80, north = 41.10, east = 29.15)
    private val camera = MapCamera(lat = 41.0, lng = 29.0, zoom = 12f)
    private val repository = FakeMapFartRepository()
    private val follows = FakeFollowRepository()
    private val preferences = FakePreferencesRepository()
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val regionCounts = FakeRegionCountRepository()
    private val userStats = FakeUserStatsRepository()
    private val profiles = FakeProfileRepository()

    private fun viewModel() = MapViewModel(
        visibleFarts = ObserveVisibleMapFarts(repository, FakeSafetyRepository()),
        sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)),
        preferences = preferences,
        analytics = AnalyticsTracker { tracked += it },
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

    private fun logged(visibility: VisibilityMode) =
        LoggedFart("f1", 41.02, 29.03, visibility, queuedOffline = false, avatarId = "avatar_free_bean", flavorStep = 3)

    @Test
    fun beTheFirstOpensTheLogSheet() = runTest {
        val vm = viewModel()
        val events = events(vm)
        vm.onAction(MapAction.CameraIdle(viewport, camera))

        vm.onAction(MapAction.LogFartTapped)

        assertEquals(listOf<MapEvent>(MapEvent.OpenLogFart), events)
    }

    @Test
    fun aLoggedFartMovesTheMapToItsPublicPoint() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(MapAction.FocusLogged(logged(VisibilityMode.PUBLIC)))

        assertEquals(listOf<MapEvent>(MapEvent.MoveCamera(MapCamera(41.02, 29.03, MapState.CENTER_ZOOM))), events)
        assertEquals(MapFilter.EVERYONE, vm.state.value.filter)
    }

    @Test
    fun aNonPublicLogUnderEveryoneSwitchesToMineWithoutSavingIt() = runTest {
        val vm = viewModel()
        vm.onAction(MapAction.CameraIdle(viewport, camera))

        vm.onAction(MapAction.FocusLogged(logged(VisibilityMode.FOLLOWERS)))

        assertEquals(MapFilter.MINE, vm.state.value.filter)
        assertEquals(MapSource.Mine("me"), repository.queries.last().source)
        assertEquals(0, preferences.mapFilterWrites)
    }

    @Test
    fun anyLogUnderFollowersSwitchesToMine() = runTest {
        // Friends never shows the user's own farts, whatever their visibility.
        val vm = viewModel()
        vm.onAction(MapAction.FilterSelected(MapFilter.FOLLOWERS))

        vm.onAction(MapAction.FocusLogged(logged(VisibilityMode.PUBLIC)))

        assertEquals(MapFilter.MINE, vm.state.value.filter)
        assertEquals(MapFilter.FOLLOWERS, preferences.savedMapFilter)
    }

    @Test
    fun underMineTheFilterStays() = runTest {
        preferences.savedMapFilter = MapFilter.MINE
        val vm = viewModel()

        vm.onAction(MapAction.FocusLogged(logged(VisibilityMode.PRIVATE)))

        assertEquals(MapFilter.MINE, vm.state.value.filter)
    }

    // ---- the marker drop (log-fart chunk 5, logged-confirmation decision 1) ----

    private val target = MapCamera(41.02, 29.03, MapState.CENTER_ZOOM)
    private val around = MapViewport(south = 41.0, west = 29.0, north = 41.04, east = 29.06)

    private fun mine(id: String) = MapFart(id, "me", 41.02, 29.03, 3, 1_764_000_000_000L, VisibilityMode.PUBLIC)

    @Test
    fun theNewMarkerDropsOnceTheCameraRestsOnItAndItHasLoaded() = runTest {
        val vm = viewModel()
        vm.onAction(MapAction.CameraIdle(viewport, camera))
        vm.onAction(MapAction.FocusLogged(logged(VisibilityMode.PUBLIC)))
        repository.emit(MapFartsUpdate.Loaded(listOf(mine("f1")), isFromCache = true))
        assertNull(vm.state.value.dropping, "not before the camera lands")

        vm.onAction(MapAction.CameraIdle(around, target))
        repository.emit(MapFartsUpdate.Loaded(listOf(mine("f1")), isFromCache = true))

        assertEquals(DroppingFart("f1", "avatar_free_bean", 3, pending = false), vm.state.value.dropping)
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.MarkerAppeared(AnalyticsEvent.DelayBucket.UNDER_1S, offline = false)),
            tracked.filterIsInstance<AnalyticsEvent.MarkerAppeared>(),
        )

        vm.onAction(MapAction.DropLanded)
        assertNull(vm.state.value.dropping)
    }

    @Test
    fun noDropWhenTheMarkerNeverShowsUp() = runTest {
        val vm = viewModel()
        vm.onAction(MapAction.CameraIdle(viewport, camera))
        vm.onAction(MapAction.FocusLogged(logged(VisibilityMode.PUBLIC)))
        vm.onAction(MapAction.CameraIdle(around, target))

        advanceTimeBy(6.seconds)
        runCurrent()
        repository.emit(MapFartsUpdate.Loaded(listOf(mine("f1")), isFromCache = false))

        assertNull(vm.state.value.dropping)
        assertEquals(0, tracked.count { it is AnalyticsEvent.MarkerAppeared })
    }

    @Test
    fun theDelayBucketsCoverEveryWait() {
        assertEquals(AnalyticsEvent.DelayBucket.UNDER_1S, AnalyticsEvent.DelayBucket.of(999))
        assertEquals(AnalyticsEvent.DelayBucket.ONE_TO_3S, AnalyticsEvent.DelayBucket.of(1_000))
        assertEquals(AnalyticsEvent.DelayBucket.THREE_TO_10S, AnalyticsEvent.DelayBucket.of(3_000))
        assertEquals(AnalyticsEvent.DelayBucket.OVER_10S, AnalyticsEvent.DelayBucket.of(10_000))
    }
}

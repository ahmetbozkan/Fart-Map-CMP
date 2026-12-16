package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapArea
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.MapSource
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.map.MapLayer
import com.ahmetbozkan.fartmap.core.domain.map.RegionBubble
import com.ahmetbozkan.fartmap.core.domain.map.RegionCount
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountsUpdate
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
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
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.feature.map.domain.MarkerClustering
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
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

/** Explore-map chunk 4: zoom layers, region counts, clustering taps, the HUD and the empty card. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MapViewModelLayersTest {
    private val now = 1_764_000_000_000L // 2025-11-24 UTC
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(now)
    }

    private val istanbul = MapViewport(south = 40.92, west = 28.80, north = 41.10, east = 29.15)
    private val city = MapCamera(41.0, 29.0, 12f)
    private val marmara = MapViewport(south = 40.0, west = 27.5, north = 41.8, east = 30.5)
    private val regional = MapCamera(41.0, 29.0, 9f)
    private val turkey = MapViewport(south = 35.0, west = 25.0, north = 43.0, east = 45.0)
    private val country = MapCamera(39.0, 35.0, 6f)

    private val farts = FakeMapFartRepository()
    private val follows = FakeFollowRepository()
    private val regions = FakeRegionCountRepository()
    private val userStats = FakeUserStatsRepository()
    private val profiles = FakeProfileRepository()
    private val preferences = FakePreferencesRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(analytics: AnalyticsTracker = AnalyticsTracker { }) = MapViewModel(
        visibleFarts = ObserveVisibleMapFarts(farts, FakeSafetyRepository()),
        sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)),
        preferences = preferences,
        analytics = analytics,
        location = FakeLocationProvider(),
        clock = clock,
        regionCounts = regions,
        userStats = userStats,
        profiles = profiles,
        follows = follows,
        zone = TimeZone.UTC,
    )

    private fun fart(id: String, lat: Double, lng: Double, author: String = "other") =
        MapFart(id, author, lat, lng, 3, now - 7_200_000, VisibilityMode.PUBLIC)

    private fun TestScope.events(vm: MapViewModel): List<MapEvent> {
        val events = mutableListOf<MapEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun MapViewModel.idle(viewport: MapViewport, camera: MapCamera) =
        onAction(MapAction.CameraIdle(viewport, camera))

    // Zoom layers

    @Test
    fun belowCityZoomGlobalReadsGeohashFourRegionCountsAndNoFarts() = runTest {
        val vm = viewModel()
        vm.idle(istanbul, city)
        farts.emit(MapFartsUpdate.Loaded(listOf(fart("a", 41.0, 29.0)), isFromCache = false))
        val fartQueries = farts.queries.size

        vm.idle(marmara, regional)

        assertEquals(MapLayer.FINE_REGIONS, vm.state.value.layer)
        assertEquals(4, regions.queries.single().level)
        assertTrue(vm.state.value.farts.isEmpty())
        assertTrue(vm.state.value.clustered.singles.isEmpty())
        assertEquals(MapDataStatus.Loading, vm.state.value.status)
        assertEquals(fartQueries, farts.queries.size)
    }

    @Test
    fun furtherOutTheCoarseGeohashThreeCountsTakeOver() = runTest {
        val vm = viewModel()

        vm.idle(turkey, country)

        assertEquals(MapLayer.COARSE_REGIONS, vm.state.value.layer)
        val query = regions.queries.single()
        assertEquals(3, query.level)
        val prefixes = (query.area as MapArea.Cells).prefixes
        assertTrue(prefixes.all { it.length <= 3 }, "a prefix never splits a cell: $prefixes")
        assertTrue(farts.queries.isEmpty())
    }

    @Test
    fun regionCountsSumTheLastSevenDaysAndHideEmptyCells() = runTest {
        val vm = viewModel()
        vm.idle(marmara, regional)

        regions.emit(
            RegionCountsUpdate.Loaded(
                listOf(
                    RegionCount("sxk9", 4, 41.0, 28.9, mapOf("2025-11-24" to 2, "2025-11-20" to 3, "2025-11-01" to 50)),
                    RegionCount("sxk3", 4, 40.8, 29.1, mapOf("2025-11-01" to 9)),
                ),
                isFromCache = false,
            ),
        )

        assertEquals(listOf(RegionBubble("sxk9", 4, 41.0, 28.9, 5)), vm.state.value.regions)
        assertEquals(MapDataStatus.Ready(isFromCache = false), vm.state.value.status)
    }

    @Test
    fun mapViewedCountsTheRegionBubblesWhenZoomedOut() = runTest {
        val tracked = mutableListOf<AnalyticsEvent>()
        val vm = viewModel(AnalyticsTracker { tracked += it })
        vm.idle(marmara, regional)
        vm.onAction(MapAction.Shown)

        regions.emit(
            RegionCountsUpdate.Loaded(
                listOf(
                    RegionCount("sxk9", 4, 41.0, 28.9, mapOf("2025-11-24" to 2)),
                    RegionCount("sxk3", 4, 40.8, 29.1, mapOf("2025-11-23" to 1)),
                ),
                isFromCache = false,
            ),
        )

        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.MapViewed(2, MapFilter.EVERYONE)), tracked)
    }

    @Test
    fun zoomingBackInDropsTheBubblesAndQueriesFartsAgain() = runTest {
        val vm = viewModel()
        vm.idle(marmara, regional)
        regions.emit(
            RegionCountsUpdate.Loaded(listOf(RegionCount("sxk9", 4, 41.0, 28.9, mapOf("2025-11-24" to 1))), false)
        )

        vm.idle(istanbul, city)

        assertEquals(MapLayer.FARTS, vm.state.value.layer)
        assertTrue(vm.state.value.regions.isEmpty())
        assertEquals(MapSource.Public, farts.queries.last().source)
    }

    @Test
    fun underMyZoomedOutStillShowsTheUsersOwnFartsClustered() = runTest {
        preferences.savedMapFilter = MapFilter.MINE
        val vm = viewModel()

        vm.idle(turkey, country)
        farts.emit(
            MapFartsUpdate.Loaded(
                listOf(fart("a", 41.0, 29.0, "me"), fart("b", 41.001, 29.001, "me")),
                isFromCache = false,
            ),
        )

        assertEquals(MapLayer.FARTS, vm.state.value.layer)
        assertTrue(regions.queries.isEmpty())
        assertEquals(MapSource.Mine("me"), farts.queries.last().source)
        assertEquals(2, vm.state.value.clustered.clusters.single().count)
    }

    @Test
    fun underFriendsZoomedOutStillShowsFriendFartsNotRegions() = runTest {
        preferences.savedMapFilter = MapFilter.FOLLOWERS
        val vm = viewModel()

        vm.idle(turkey, country)

        assertEquals(MapLayer.FARTS, vm.state.value.layer)
        assertTrue(regions.queries.isEmpty())
        assertEquals(MapSource.Friends("me"), farts.queries.last().source)
    }

    @Test
    fun switchingToMyWhileZoomedOutLeavesTheRegionLayer() = runTest {
        val vm = viewModel()
        vm.idle(marmara, regional)

        vm.onAction(MapAction.FilterSelected(MapFilter.MINE))

        assertEquals(MapLayer.FARTS, vm.state.value.layer)
        assertEquals(MapSource.Mine("me"), farts.queries.last().source)
    }

    @Test
    fun aFailedRegionReadShowsTheErrorAndRetryReadsAgain() = runTest {
        val vm = viewModel()
        vm.idle(marmara, regional)

        regions.emit(RegionCountsUpdate.Failed(AppError.NetworkUnavailable))
        assertEquals(MapDataStatus.Failed(AppError.NetworkUnavailable), vm.state.value.status)

        vm.onAction(MapAction.Retry)

        assertEquals(2, regions.queries.size)
        assertEquals(MapDataStatus.Loading, vm.state.value.status)
    }

    // Taps

    @Test
    fun tappingAClusterZoomsIntoIt() = runTest {
        val vm = viewModel()
        val events = events(vm)
        vm.idle(istanbul, city)
        farts.emit(MapFartsUpdate.Loaded(listOf(fart("a", 41.0, 29.0), fart("b", 41.0005, 29.0005)), false))
        val cluster = vm.state.value.clustered.clusters.single()

        vm.onAction(MapAction.MarkerTapped(cluster.id))

        val move = events.single() as MapEvent.MoveCamera
        assertEquals(MarkerClustering.zoomInto(cluster, city, istanbul), move.camera)
        assertNull(vm.state.value.selectedFart)
    }

    @Test
    fun tappingARegionBubbleZoomsIntoItsCell() = runTest {
        val vm = viewModel()
        val events = events(vm)
        vm.idle(marmara, regional)
        regions.emit(
            RegionCountsUpdate.Loaded(listOf(RegionCount("sxk9", 4, 41.0, 28.9, mapOf("2025-11-24" to 1))), false)
        )

        vm.onAction(MapAction.MarkerTapped("region:sxk9"))

        assertEquals(MapEvent.MoveCamera(MapCamera(41.0, 28.9, MapLayer.zoomInto(4))), events.single())
    }

    @Test
    fun officialLandmarksAndTheOpenFartStayOutOfClusters() = runTest {
        val vm = viewModel()
        vm.idle(istanbul, city)
        val official = fart("official_x", 41.0002, 29.0002, MapFart.OFFICIAL_AUTHOR_UID).copy(isOfficial = true)

        farts.emit(
            MapFartsUpdate.Loaded(listOf(fart("a", 41.0, 29.0), fart("b", 41.0005, 29.0005), official), false),
        )
        assertEquals(listOf("official_x"), vm.state.value.clustered.singles.map { it.id })

        vm.onAction(MapAction.MarkerTapped("official_x"))
        assertEquals("official_x", vm.state.value.selectedFart?.id)
    }

    @Test
    fun aClosedFartRejoinsItsClusterAtOnce() = runTest {
        val vm = viewModel()
        val street = MapCamera(41.0, 29.0, MarkerClustering.MAX_CLUSTER_ZOOM.toFloat())
        vm.idle(istanbul, street)
        farts.emit(
            MapFartsUpdate.Loaded(
                listOf(fart("a", 41.0, 29.0), fart("b", 41.0003, 29.0003), fart("c", 41.0005, 29.0005)),
                false,
            ),
        )
        vm.onAction(MapAction.MarkerTapped("a"))
        vm.idle(istanbul, city)
        assertEquals(listOf("a"), vm.state.value.clustered.singles.map { it.id })
        assertEquals(2, vm.state.value.clustered.clusters.single().count)

        vm.onAction(MapAction.DetailDismissed)

        assertTrue(vm.state.value.clustered.singles.isEmpty())
        assertEquals(3, vm.state.value.clustered.clusters.single().count)
    }

    // Empty card

    @Test
    fun theEmptyCardShowsOnlyWhenZoomedInLoadedCompleteAndEmpty() = runTest {
        val vm = viewModel()
        vm.idle(istanbul, city)
        assertFalse(vm.state.value.showBeTheFirst) // still loading

        farts.emit(MapFartsUpdate.Loaded(emptyList(), isFromCache = false))
        assertTrue(vm.state.value.showBeTheFirst)

        farts.emit(MapFartsUpdate.Loaded(emptyList(), isFromCache = false, isTruncated = true))
        assertFalse(vm.state.value.showBeTheFirst) // capped: "zoom in", not "nobody here"

        farts.emit(MapFartsUpdate.Loaded(listOf(fart("a", 41.0, 29.0)), isFromCache = false))
        assertFalse(vm.state.value.showBeTheFirst)

        vm.idle(marmara, regional)
        regions.emit(RegionCountsUpdate.Loaded(emptyList(), isFromCache = false))
        assertFalse(vm.state.value.showBeTheFirst)
    }

    // Filter and HUD

    @Test
    fun aStoredFriendsFilterIsRestored() = runTest {
        preferences.savedMapFilter = MapFilter.FOLLOWERS

        assertEquals(MapFilter.FOLLOWERS, viewModel().state.value.filter)
    }

    @Test
    fun theHudShowsTheServerKeptTotalAndTheAvatar() = runTest {
        val vm = viewModel()
        assertEquals(MapHud(), vm.state.value.hud)

        userStats.emit(UserStatsUpdate.Loaded(UserStats(fartsLogged = 42, reactionsReceived = 1, daysActive = 3)))
        profiles.publicProfiles.value = mapOf("me" to PublicProfile("Sneaky Bean 12", avatarId = "avatar_free_bean"))

        assertEquals(MapHud(avatarId = "avatar_free_bean", fartsLogged = 42, streak = 0), vm.state.value.hud)

        userStats.emit(UserStatsUpdate.Failed)
        assertEquals(42, vm.state.value.hud.fartsLogged)
    }

    @Test
    fun theHudStreakIsTheOneShownTodayAndZeroOnceADayWasMissed() = runTest {
        val vm = viewModel()
        fun stats(last: LocalDate) = UserStatsUpdate.Loaded(
            UserStats(fartsLogged = 9, reactionsReceived = 0, daysActive = 4, currentStreak = 4, lastStreakDay = last),
        )

        userStats.emit(stats(LocalDate(2025, 11, 23))) // yesterday: still alive
        assertEquals(4, vm.state.value.hud.streak)

        userStats.emit(stats(LocalDate(2025, 11, 21))) // missed a day
        assertEquals(0, vm.state.value.hud.streak)
    }

    @Test
    fun theHudButtonsOpenProfileAndSettings() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(MapAction.AvatarTapped)
        vm.onAction(MapAction.SettingsTapped)

        assertEquals(listOf(MapEvent.OpenProfile, MapEvent.OpenSettings), events)
    }
}

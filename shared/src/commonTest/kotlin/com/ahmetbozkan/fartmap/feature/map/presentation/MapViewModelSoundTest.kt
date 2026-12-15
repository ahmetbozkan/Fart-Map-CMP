package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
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
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** STORY-01-05-04: a marker tap plays the fart's sound unless "Play sounds on tap" is off; the sheet replays it. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MapViewModelSoundTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
    }
    private val viewport = MapViewport(south = 40.92, west = 28.80, north = 41.10, east = 29.15)
    private val camera = MapCamera(lat = 41.0, lng = 29.0, zoom = 12f)

    private val maps = FakeMapFartRepository()
    private val follows = FakeFollowRepository()
    private val preferences = FakePreferencesRepository()

    private val loud = fart("loud", sound = "sound_free_thunder")
    private val quiet = fart("quiet", sound = null)
    private val paid = fart("paid", sound = "sound_paid_tuba")
    private val foghorn = fart("foghorn", sound = "sound_foghorn")

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun fart(id: String, sound: String?) = MapFart(
        id = id,
        authorUid = "other",
        lat = 41.0,
        lng = 29.0,
        flavorLevel = 3,
        timestampEpochMs = NOW - 60_000,
        visibility = VisibilityMode.PUBLIC,
        soundId = sound,
    )

    private val regionCounts = FakeRegionCountRepository()
    private val userStats = FakeUserStatsRepository()
    private val profiles = FakeProfileRepository()
    private val tracked = mutableListOf<AnalyticsEvent>()

    private fun viewModel() = MapViewModel(
        visibleFarts = ObserveVisibleMapFarts(maps, FakeSafetyRepository()),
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

    private fun List<MapEvent>.sounds(): List<String> = filterIsInstance<MapEvent.PlaySound>().map { it.soundId }

    private suspend fun loaded(vm: MapViewModel) {
        vm.onAction(MapAction.CameraIdle(viewport, camera))
        maps.emit(MapFartsUpdate.Loaded(listOf(loud, quiet, paid, foghorn), isFromCache = false))
    }

    @Test
    fun tappingAFartWithASoundPlaysIt() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.MarkerTapped("loud"))

        assertEquals(listOf("sound_free_thunder"), events.sounds())
        assertEquals("loud", vm.state.value.selectedMarkerId, "the sheet opens as well")
    }

    @Test
    fun aFartWithoutASoundOrWithAnUnbundledOneIsSilent() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.MarkerTapped("quiet"))
        vm.onAction(MapAction.MarkerTapped("paid"))

        assertTrue(events.sounds().isEmpty())
    }

    @Test
    fun aCarouselCardPlaysTheFartsSoundLikeAMarkerTap() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.CarouselCardTapped("loud"))

        assertEquals(listOf("sound_free_thunder"), events.sounds())
    }

    @Test
    fun withTheToggleOffACarouselCardIsSilent() = runTest {
        preferences.markerSounds.value = false
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.CarouselCardTapped("loud"))

        assertTrue(events.sounds().isEmpty())
    }

    @Test
    fun withTheToggleOffATapIsSilent() = runTest {
        preferences.markerSounds.value = false
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.MarkerTapped("loud"))

        assertTrue(events.sounds().isEmpty())
    }

    @Test
    fun turningTheToggleBackOnAppliesToTheNextTap() = runTest {
        preferences.markerSounds.value = false
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        preferences.markerSounds.value = true
        vm.onAction(MapAction.MarkerTapped("loud"))

        assertEquals(listOf("sound_free_thunder"), events.sounds())
    }

    @Test
    fun aTapBeforeTheStoredValueArrivesIsSilent() = runTest {
        preferences.markerSoundsGate = CompletableDeferred()
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.MarkerTapped("loud"))

        assertTrue(events.sounds().isEmpty())
    }

    @Test
    fun theSheetControlPlaysEvenWithTheToggleOff() = runTest {
        preferences.markerSounds.value = false
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)
        vm.onAction(MapAction.MarkerTapped("loud"))

        vm.onAction(MapAction.PlaySoundTapped)

        assertEquals(listOf("sound_free_thunder"), events.sounds())
    }

    @Test
    fun theSheetControlDoesNothingWithoutAnOpenFartOrASound() = runTest {
        val vm = viewModel()
        val events = events(vm)
        loaded(vm)

        vm.onAction(MapAction.PlaySoundTapped)
        vm.onAction(MapAction.MarkerTapped("quiet"))
        vm.onAction(MapAction.PlaySoundTapped)

        assertTrue(events.sounds().isEmpty())
    }

    /** `sound_played` (fart-detail chunk 3): auto on open, button from ▶, with the paid flag; nothing when silent. */
    @Test
    fun everyPlayedSoundIsTrackedWithItsTriggerAndPaidFlag() = runTest {
        val vm = viewModel()
        loaded(vm)

        vm.onAction(MapAction.MarkerTapped("loud"))
        vm.onAction(MapAction.MarkerTapped("foghorn"))
        vm.onAction(MapAction.PlaySoundTapped)
        vm.onAction(MapAction.MarkerTapped("quiet"))
        vm.onAction(MapAction.PlaySoundTapped)

        assertEquals(
            listOf(
                AnalyticsEvent.SoundPlayed(AnalyticsEvent.SoundTrigger.AUTO, isPaid = false),
                AnalyticsEvent.SoundPlayed(AnalyticsEvent.SoundTrigger.AUTO, isPaid = true),
                AnalyticsEvent.SoundPlayed(AnalyticsEvent.SoundTrigger.BUTTON, isPaid = true),
            ),
            tracked.filterIsInstance<AnalyticsEvent.SoundPlayed>(),
        )
    }

    /** `fart_expanded`: the open fart reached full height; nothing open, nothing tracked. */
    @Test
    fun reachingFullHeightIsTrackedForTheOpenFart() = runTest {
        val vm = viewModel()
        loaded(vm)

        vm.onAction(MapAction.SheetExpanded)
        vm.onAction(MapAction.MarkerTapped("loud"))
        vm.onAction(MapAction.SheetExpanded)

        assertEquals(
            listOf(AnalyticsEvent.FartExpanded(isOwn = false, isOfficial = false)),
            tracked.filterIsInstance<AnalyticsEvent.FartExpanded>(),
        )
    }

    private companion object {
        const val NOW = 1_764_000_000_000L
    }
}

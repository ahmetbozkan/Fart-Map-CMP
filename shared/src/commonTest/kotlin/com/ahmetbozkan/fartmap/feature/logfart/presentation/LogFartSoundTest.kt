package com.ahmetbozkan.fartmap.feature.logfart.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeLogDraftRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.Logger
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** STORY-01-05-04: the sound picker previews a pick; the "Play sounds on tap" switch is a device preference. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class LogFartSoundTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_764_000_003_000L)
    }
    private val sessions =
        InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
    private val location = FakeLocationProvider(
        status = LocationPermission.GRANTED,
        lookup = LocationLookup.Found(DeviceLocation(41.05, 29.02)),
    )
    private val farts = FakeFartRepository()
    private val preferences = FakePreferencesRepository()
    private val tuba = CosmeticItem("sound_paid_tuba", CosmeticType.SOUND, "Tuba Solo", false, true, 40)
    private val cosmetics = FakeCosmeticRepository(catalog = StarterCosmetics.items + tuba)

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = LogFartViewModel(
        startCamera = MapCamera(41.0, 29.0, 12f),
        sessions = sessions,
        preferences = preferences,
        location = location,
        network = FakeNetworkStatus(),
        farts = farts,
        cosmetics = cosmetics,
        drafts = FakeLogDraftRepository(),
        analytics = AnalyticsTracker { },
        logger = Logger(sinks = emptyList()),
        clock = clock,
    )

    private fun TestScope.events(vm: LogFartViewModel): List<LogFartEvent> {
        val events = mutableListOf<LogFartEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun List<LogFartEvent>.sounds() = filterIsInstance<LogFartEvent.PlaySound>().map { it.soundId }

    @Test
    fun pickingAUsableSoundPreviewsItAndARetapPlaysAgain() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.SoundSelected("sound_free_squeak"))
        vm.onAction(LogFartAction.SoundSelected("sound_free_squeak"))
        vm.onAction(LogFartAction.SoundSelected("sound_free_thunder"))

        assertEquals(listOf("sound_free_squeak", "sound_free_squeak", "sound_free_thunder"), events.sounds())
    }

    @Test
    fun noSoundAndLockedOrUnknownChipsAreSilent() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.SoundSelected(null))
        vm.onAction(LogFartAction.SoundSelected("sound_paid_tuba"))
        vm.onAction(LogFartAction.SoundSelected("sound_made_up"))

        assertTrue(events.sounds().isEmpty())
    }

    @Test
    fun nothingPlaysWhileUploadingButTheSwitchStillWorks() = runTest {
        val vm = viewModel()
        val events = events(vm)
        lateinit var during: LogFartState
        farts.onCreate = {
            vm.onAction(LogFartAction.SoundSelected("sound_free_squeak"))
            vm.onAction(LogFartAction.PlaySoundsOnTapChanged(false))
            during = vm.state.value
        }

        vm.onAction(LogFartAction.Submit)

        assertEquals(LogStatus.UPLOADING, during.status)
        assertTrue(events.sounds().isEmpty())
        assertFalse(during.playSoundsOnTap)
        assertFalse(preferences.markerSounds.value)
    }

    @Test
    fun theSwitchStartsFromTheStoredValue() = runTest {
        preferences.markerSounds.value = false

        assertFalse(viewModel().state.value.playSoundsOnTap)
    }

    @Test
    fun theSwitchSavesAndDoesNotMarkTheFormDirty() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.PlaySoundsOnTapChanged(false))

        assertFalse(vm.state.value.playSoundsOnTap)
        assertFalse(preferences.markerSounds.value)
        assertEquals(1, preferences.markerSoundWrites)
        assertFalse(vm.state.value.isDirty)
    }

    @Test
    fun aFlipBeforeTheStoredValueLoadsIsNotOverwritten() = runTest {
        val gate = CompletableDeferred<Unit>()
        preferences.markerSoundsGate = gate
        val vm = viewModel()

        vm.onAction(LogFartAction.PlaySoundsOnTapChanged(false))
        preferences.markerSoundsGate = null
        preferences.markerSounds.value = true // as if the store still held the old value when the read completes
        gate.complete(Unit)

        assertFalse(vm.state.value.playSoundsOnTap)
    }
}

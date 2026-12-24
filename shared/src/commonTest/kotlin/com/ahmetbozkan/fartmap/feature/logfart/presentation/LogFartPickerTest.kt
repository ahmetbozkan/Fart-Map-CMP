package com.ahmetbozkan.fartmap.feature.logfart.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeBannedTermsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeLogDraftRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

/** log-fart chunk 4, `screens/picker-sheet.md`: the "All" picker sheet's state, picks, previews and analytics. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class LogFartPickerTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_764_000_003_000L)
    }
    private val sessions =
        InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
    private val farts = FakeFartRepository()
    private val king = CosmeticItem("avatar_paid_king", CosmeticType.AVATAR, "King", false, true, 50)
    private val trumpet = CosmeticItem("sound_trumpet_solo", CosmeticType.SOUND, "Trumpet Solo", false, true, 40)
    private val unbundled = CosmeticItem("sound_paid_opera", CosmeticType.SOUND, "Opera", false, true, 50)
    private val cosmetics = FakeCosmeticRepository(catalog = StarterCosmetics.items + king + trumpet + unbundled)
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val unlocks = FakeRewardedUnlockRepository()

    private fun viewModel() = LogFartViewModel(
        entry = AnalyticsEvent.LogEntry.FAB,
        sessions = sessions,
        preferences = FakePreferencesRepository(),
        location = FakeLocationProvider(
            status = LocationPermission.GRANTED,
            lookup = LocationLookup.Found(DeviceLocation(41.05, 29.02)),
        ),
        network = FakeNetworkStatus(),
        farts = farts,
        cosmetics = cosmetics,
        unlocks = unlocks,
        drafts = FakeLogDraftRepository(),
        bannedTerms = FakeBannedTermsRepository(),
        analytics = AnalyticsTracker { tracked += it },
        logger = Logger(sinks = emptyList()),
        clock = clock,
        zone = TimeZone.UTC,
    )

    private fun TestScope.events(vm: LogFartViewModel): List<LogFartEvent> {
        val events = mutableListOf<LogFartEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun List<LogFartEvent>.played() = filterIsInstance<LogFartEvent.PlaySound>().map { it.soundId }

    @Test
    fun openingAPickerShowsItAndTracksItsType() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.OpenPicker(CosmeticType.SOUND))

        assertEquals(CosmeticType.SOUND, vm.state.value.picker)
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.CosmeticPickerOpened(CosmeticType.SOUND)),
            tracked.filterIsInstance<AnalyticsEvent.CosmeticPickerOpened>(),
        )
        assertEquals(
            mapOf<String, Any>("type" to "sound"),
            AnalyticsEvent.CosmeticPickerOpened(CosmeticType.SOUND).params,
        )

        vm.onAction(LogFartAction.ClosePicker)
        assertNull(vm.state.value.picker)
    }

    @Test
    fun aUsableAvatarPickSelectsAndClosesTheAvatarPicker() = runTest {
        val vm = viewModel()
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))

        vm.onAction(LogFartAction.AvatarSelected("avatar_free_cloud"))

        assertEquals("avatar_free_cloud", vm.state.value.avatarId)
        assertNull(vm.state.value.picker)
    }

    @Test
    fun aSoundPickSelectsPlaysAndKeepsTheSoundPickerOpen() = runTest {
        val vm = viewModel()
        val events = events(vm)
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.SOUND))

        vm.onAction(LogFartAction.SoundSelected("sound_free_squeak"))

        assertEquals("sound_free_squeak", vm.state.value.soundId)
        assertEquals(CosmeticType.SOUND, vm.state.value.picker)
        assertEquals(listOf("sound_free_squeak"), events.played())
    }

    @Test
    fun aLockedTapKeepsThePickerOpenAndOpensTheUnlockSheet() = runTest {
        val vm = viewModel()
        val events = events(vm)
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))

        vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))

        assertEquals(CosmeticType.AVATAR, vm.state.value.picker)
        assertEquals(
            listOf(UnlockTarget.Item("avatar_paid_king")),
            events.filterIsInstance<LogFartEvent.OpenUnlock>().map { it.target },
        )
    }

    @Test
    fun anAvatarUnlockSelectsItAndClosesTheAvatarPicker() = runTest {
        val vm = viewModel()
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))
        cosmetics.owned.value = setOf("avatar_paid_king")

        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("avatar_paid_king")))

        assertEquals("avatar_paid_king", vm.state.value.avatarId)
        assertNull(vm.state.value.picker)
    }

    @Test
    fun aPendingAvatarUnlockClosesThePickerOnlyOnceItArrives() = runTest {
        val vm = viewModel()
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))

        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("avatar_paid_king")))
        assertEquals(CosmeticType.AVATAR, vm.state.value.picker)

        cosmetics.owned.value = setOf("avatar_paid_king")

        assertEquals("avatar_paid_king", vm.state.value.avatarId)
        assertNull(vm.state.value.picker)
    }

    @Test
    fun aSoundUnlockSelectsItAndKeepsTheSoundPickerOpen() = runTest {
        val vm = viewModel()
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.SOUND))
        cosmetics.owned.value = setOf("sound_trumpet_solo")

        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("sound_trumpet_solo")))

        assertEquals("sound_trumpet_solo", vm.state.value.soundId)
        assertEquals(CosmeticType.SOUND, vm.state.value.picker)
    }

    @Test
    fun previewingALockedSoundPlaysItWithoutSelectingIt() = runTest {
        val vm = viewModel()
        val events = events(vm)
        val before = vm.state.value

        vm.onAction(LogFartAction.PreviewSound("sound_trumpet_solo"))
        vm.onAction(LogFartAction.PreviewSound("sound_paid_opera"))
        vm.onAction(LogFartAction.PreviewSound("sound_made_up"))

        assertEquals(listOf("sound_trumpet_solo"), events.played())
        assertEquals(before.soundId, vm.state.value.soundId)
        assertFalse(vm.state.value.isDirty)
        assertTrue(events.filterIsInstance<LogFartEvent.OpenUnlock>().isEmpty())
    }

    @Test
    fun thePickerDoesNotOpenWhileUploading() = runTest {
        val vm = viewModel()
        lateinit var during: LogFartState
        farts.onCreate = {
            vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))
            during = vm.state.value
        }

        vm.onAction(LogFartAction.Submit)

        assertEquals(LogStatus.UPLOADING, during.status)
        assertNull(during.picker)
        assertTrue(tracked.none { it is AnalyticsEvent.CosmeticPickerOpened })
    }

    @Test
    fun everyOpenIsTracked() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))
        vm.onAction(LogFartAction.ClosePicker)
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))

        assertEquals(2, tracked.count { it is AnalyticsEvent.CosmeticPickerOpened })
    }

    @Test
    fun reTappingTheSelectedAvatarClosesThePicker() = runTest {
        val vm = viewModel()
        vm.onAction(LogFartAction.OpenPicker(CosmeticType.AVATAR))

        vm.onAction(LogFartAction.AvatarSelected(vm.state.value.avatarId))

        assertNull(vm.state.value.picker)
    }
}

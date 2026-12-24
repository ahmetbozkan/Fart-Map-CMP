package com.ahmetbozkan.fartmap.feature.logfart.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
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
import com.ahmetbozkan.fartmap.feature.logfart.domain.LogDraft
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** STORY-01-06-02 acceptance 7: locked chips open the unlock sheet; an unlock from the sheet selects the item. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class LogFartUnlockTest {
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_764_000_003_000L)
    }
    private val sessions =
        InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
    private val farts = FakeFartRepository()
    private val king = CosmeticItem("avatar_paid_king", CosmeticType.AVATAR, "King", false, true, 50)
    private val tuba = CosmeticItem("sound_paid_tuba", CosmeticType.SOUND, "Tuba Solo", false, true, 40)
    private val cosmetics = FakeCosmeticRepository(catalog = StarterCosmetics.items + king + tuba)

    private var bannedTerms = FakeBannedTermsRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val unlocks = FakeRewardedUnlockRepository()

    private val drafts = FakeLogDraftRepository()

    private fun viewModel(pick: CosmeticPick? = null) = LogFartViewModel(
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
        drafts = drafts,
        bannedTerms = bannedTerms,
        analytics = AnalyticsTracker { },
        logger = Logger(sinks = emptyList()),
        clock = clock,
        zone = TimeZone.UTC,
        pick = pick,
    )

    private fun TestScope.events(vm: LogFartViewModel): List<LogFartEvent> {
        val events = mutableListOf<LogFartEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun List<LogFartEvent>.unlocks() = filterIsInstance<LogFartEvent.OpenUnlock>().map { it.target }

    @Test
    fun aLockedChipOpensTheSheetAndKeepsTheSelection() = runTest {
        val vm = viewModel()
        val events = events(vm)
        val before = vm.state.value

        vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))
        vm.onAction(LogFartAction.SoundSelected("sound_paid_tuba"))

        assertEquals(
            listOf(UnlockTarget.Item("avatar_paid_king"), UnlockTarget.Item("sound_paid_tuba")),
            events.unlocks()
        )
        assertEquals(before.avatarId, vm.state.value.avatarId)
        assertNull(vm.state.value.soundId)
        assertEquals(before.isDirty, vm.state.value.isDirty)
        assertTrue(events.filterIsInstance<LogFartEvent.PlaySound>().isEmpty())
    }

    @Test
    fun usableAndUnknownChipsDoNotOpenTheSheet() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.AvatarSelected("avatar_free_cloud"))
        vm.onAction(LogFartAction.SoundSelected(null))
        vm.onAction(LogFartAction.AvatarSelected("avatar_made_up"))

        assertTrue(events.unlocks().isEmpty())
        assertEquals("avatar_free_cloud", vm.state.value.avatarId)
    }

    @Test
    fun nothingHappensWhileUploading() = runTest {
        val vm = viewModel()
        val events = events(vm)
        lateinit var during: LogFartState
        farts.onCreate = {
            vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))
            cosmetics.owned.value = setOf("avatar_paid_king")
            vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("avatar_paid_king")))
            during = vm.state.value
        }

        vm.onAction(LogFartAction.Submit)

        assertEquals(LogStatus.UPLOADING, during.status)
        assertTrue(events.unlocks().isEmpty())
        assertTrue(during.avatarId != "avatar_paid_king")
    }

    @Test
    fun anUnlockThisScreenAlreadySeesSelectsTheItem() = runTest {
        val vm = viewModel()
        cosmetics.owned.value = setOf("avatar_paid_king", "sound_paid_tuba")

        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("avatar_paid_king")))
        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("sound_paid_tuba")))

        assertEquals("avatar_paid_king", vm.state.value.avatarId)
        assertEquals("sound_paid_tuba", vm.state.value.soundId)
        assertTrue(vm.state.value.isDirty)
    }

    @Test
    fun anUnlockAheadOfThisScreensOptionsIsPendingThenSelected() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("avatar_paid_king")))
        assertEquals("avatar_paid_king", vm.state.value.pendingAvatarId)
        assertTrue(vm.state.value.avatarId != "avatar_paid_king")

        cosmetics.owned.value = setOf("avatar_paid_king")

        assertEquals("avatar_paid_king", vm.state.value.avatarId)
        assertNull(vm.state.value.pendingAvatarId)
    }

    @Test
    fun aPackOrUnknownUnlockChangesNothing() = runTest {
        val vm = viewModel()
        val before = vm.state.value

        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Pack("pack_royal")))
        vm.onAction(LogFartAction.UnlockedFromSheet(UnlockTarget.Item("avatar_made_up")))

        assertEquals(before, vm.state.value)
    }

    private fun tokens(vararg itemIds: String, expiresAt: Long = Long.MAX_VALUE) =
        RewardedUnlocks(itemIds.map { UnlockToken("token_$it", it, expiresAt, isUsable = true) })

    @Test
    fun aRewardedTokenMakesItsItemUsableAndGoesOutWithTheFart() = runTest {
        // Handing off spends the tokens at once, which must not change the fart that was just sent.
        farts.onCreate = { unlocks.unlocks.value = RewardedUnlocks() }
        val vm = viewModel()
        val events = events(vm)
        unlocks.unlocks.value = tokens("avatar_paid_king", "sound_paid_tuba")

        vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))
        vm.onAction(LogFartAction.SoundSelected("sound_paid_tuba"))
        vm.onAction(LogFartAction.Submit)

        val sent = farts.created.single().second
        assertEquals("avatar_paid_king" to "token_avatar_paid_king", sent.avatarId to sent.avatarUnlockTokenId)
        assertEquals("sound_paid_tuba" to "token_sound_paid_tuba", sent.soundId to sent.soundUnlockTokenId)
        assertEquals("avatar_paid_king", events.filterIsInstance<LogFartEvent.Finished>().single().logged.avatarId)
    }

    @Test
    fun anOwnedOrUnselectedItemNeverSpendsAToken() = runTest {
        cosmetics.owned.value = setOf("avatar_paid_king")
        unlocks.unlocks.value = tokens("avatar_paid_king", "sound_paid_tuba")
        val vm = viewModel()

        vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))
        vm.onAction(LogFartAction.Submit)

        val sent = farts.created.single().second
        assertEquals("avatar_paid_king", sent.avatarId)
        assertNull(sent.avatarUnlockTokenId)
        assertNull(sent.soundUnlockTokenId)
    }

    @Test
    fun aTokenThatRanOutWhileThePhoneSleptLocksThePickInsteadOfSending() = runTest {
        val vm = viewModel()
        unlocks.unlocks.value = tokens("avatar_paid_king", expiresAt = 1)
        vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))

        vm.onAction(LogFartAction.Submit)
        assertTrue(farts.created.isEmpty())
        assertTrue(vm.state.value.avatars.isLocked("avatar_paid_king"))

        vm.onAction(LogFartAction.Submit)
        val sent = farts.created.single().second
        assertEquals(DEFAULT_AVATAR to null, sent.avatarId to sent.avatarUnlockTokenId)
    }

    @Test
    fun anExpiredTokenLocksTheItemAgain() = runTest {
        val vm = viewModel()
        unlocks.unlocks.value = tokens("avatar_paid_king")
        vm.onAction(LogFartAction.AvatarSelected("avatar_paid_king"))

        unlocks.unlocks.value = RewardedUnlocks()

        assertTrue(vm.state.value.avatars.isLocked("avatar_paid_king"))
        assertEquals(DEFAULT_AVATAR, vm.state.value.avatarId)
    }

    @Test
    fun logWithItSelectsThePickAndKeepsTheRestOfTheDraft() = runTest {
        cosmetics.owned.value = setOf("avatar_paid_king")
        drafts.stored = LogDraft(
            ownerUid = "me",
            timestampEpochMs = null,
            avatarId = "avatar_free_cloud",
            soundId = "sound_free_squeak",
            flavor = 4,
            intensity = 7.0,
            description = "Elevator, 9 floors",
            visibility = null,
        )

        val vm = viewModel(CosmeticPick("avatar_paid_king", CosmeticType.AVATAR))

        assertEquals("avatar_paid_king", vm.state.value.avatarId)
        assertEquals("sound_free_squeak", vm.state.value.soundId)
        assertEquals("Elevator, 9 floors", vm.state.value.description)
    }

    @Test
    fun logWithItWaitsForTheTokenToReachThisSheet() = runTest {
        unlocks.unlocks.value = null
        val vm = viewModel(CosmeticPick("sound_paid_tuba", CosmeticType.SOUND))
        assertNull(vm.state.value.soundId)

        unlocks.unlocks.value = tokens("sound_paid_tuba")

        assertEquals("sound_paid_tuba", vm.state.value.soundId)
        assertTrue(vm.state.value.isDirty)
    }
}

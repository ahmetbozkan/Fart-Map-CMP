package com.ahmetbozkan.fartmap.feature.profile

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.ANONYMOUS
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.LINKED
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeOwnFartsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileAction
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileEvent
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileHeaderState
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val guest = SessionState.Active("u1", ANONYMOUS, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(guest)
    private val profiles = FakeProfileRepository()
    private val stats = FakeUserStatsRepository()

    private val bean = CosmeticItem("avatar_free_bean", CosmeticType.AVATAR, "Bean Bandit", true, true, 10)
    private val cloud = CosmeticItem("avatar_free_cloud", CosmeticType.AVATAR, "Cloud Nine", true, true, 20)
    private val king = CosmeticItem("avatar_king", CosmeticType.AVATAR, "The Gas King", false, true, 30)
    private val crown = CosmeticItem("avatar_crown", CosmeticType.AVATAR, "Crown Jewel", false, true, 40)
    private val retired = CosmeticItem("avatar_old", CosmeticType.AVATAR, "Old Timer", true, false, 50)
    private val sound = CosmeticItem("sound_free_classic", CosmeticType.SOUND, "The Classic", true, true, 10)
    private val cosmetics = FakeCosmeticRepository(
        catalog = listOf(bean, cloud, king, crown, retired, sound),
        owned = setOf("avatar_crown"),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val ownFarts = FakeOwnFartsRepository()
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private var now = Instant.parse("2026-12-15T12:00:00Z")
    private val clock = object : Clock {
        override fun now(): Instant = now
    }

    private fun viewModel() = ProfileViewModel(
        sessions = sessions,
        profiles = profiles,
        stats = stats,
        cosmetics = cosmetics,
        ownFarts = ownFarts,
        analytics = AnalyticsTracker { tracked += it },
        network = network,
        clock = clock,
        zone = TimeZone.UTC,
    )

    private fun hasProfile(uid: String = "u1", name: String = "Zesty Tuba 12", avatar: String? = "avatar_free_bean") {
        profiles.publicProfiles.value = profiles.publicProfiles.value + (uid to PublicProfile(name, avatar))
    }

    private fun TestScope.recording(vm: ProfileViewModel): List<ProfileEvent> {
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    // ---- Header (acceptance 1) ----

    @Test
    fun theHeaderShowsNameAvatarAndFartCount() = runTest {
        hasProfile()
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(UserStats(fartsLogged = 7, reactionsReceived = 2, daysActive = 3)))

        assertEquals(
            ProfileHeaderState(
                loaded = true,
                displayName = "Zesty Tuba 12",
                avatarId = "avatar_free_bean",
                avatarName = "Bean Bandit",
            ),
            vm.state.value.header,
        )
        assertEquals(7, vm.state.value.stats?.farts)
        assertTrue(vm.state.value.canEditAvatar)
    }

    @Test
    fun theHeaderLoadsUntilTheProfileAndStatsArrive() = runTest {
        val vm = viewModel()

        assertEquals(ProfileHeaderState(), vm.state.value.header)
        assertFalse(vm.state.value.canEditAvatar)

        hasProfile()
        assertTrue(vm.state.value.header.loaded)
        assertNull(vm.state.value.stats) // still counting
    }

    @Test
    fun aMissingProfileDocIsLoadedWithoutANameAndCanNotEditTheAvatar() = runTest {
        profiles.publicProfiles.value = mapOf("u1" to null)
        val vm = viewModel()

        assertTrue(vm.state.value.header.loaded)
        assertNull(vm.state.value.header.displayName)
        assertFalse(vm.state.value.canEditAvatar)

        vm.onAction(ProfileAction.EditAvatar)
        assertFalse(vm.state.value.avatarPickerOpen)
    }

    @Test
    fun aNegativeCountShowsZeroAndAStatsFailureKeepsTheDash() = runTest {
        hasProfile()
        val vm = viewModel()

        stats.emit(UserStatsUpdate.Loaded(UserStats(fartsLogged = -1, reactionsReceived = 0, daysActive = 0)))
        assertEquals(0, vm.state.value.stats?.farts)

        assertFalse(vm.state.value.statsFailed)
        stats.emit(UserStatsUpdate.Failed)
        assertNull(vm.state.value.stats)
        assertTrue(vm.state.value.statsFailed)
        assertEquals("Zesty Tuba 12", vm.state.value.header.displayName) // the rest stays
    }

    @Test
    fun theAvatarNameFallsBackToTheStartersAndIsNullWhenUnknown() = runTest {
        cosmetics.catalog.value = emptyList() // catalog not seeded yet
        hasProfile(avatar = "avatar_free_cloud")
        val vm = viewModel()
        assertEquals("Cloud Nine", vm.state.value.header.avatarName)

        hasProfile(avatar = "avatar_mystery")
        assertNull(vm.state.value.header.avatarName)

        hasProfile(avatar = null)
        assertNull(vm.state.value.header.avatarName)
    }

    @Test
    fun aNewUidResubscribesAndSignOutClearsTheHeader() = runTest {
        hasProfile()
        hasProfile(uid = "u2", name = "Mighty Comet 50")
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        sessions.set(SessionState.Active("u2", LINKED, AgeBand.ADULT))
        assertEquals("Mighty Comet 50", vm.state.value.header.displayName)
        assertEquals(listOf("u1", "u2"), stats.subscriptions)
        assertEquals(listOf("u1", "u2"), cosmetics.ownedFor)

        sessions.set(SessionState.SignedOut)
        assertEquals(ProfileHeaderState(), vm.state.value.header)
        assertFalse(vm.state.value.avatarPickerOpen)
        assertFalse(vm.state.value.canEditAvatar)
        assertFalse(vm.state.value.avatarOptionsLoaded)
        assertEquals(emptyList(), vm.state.value.avatarOptions)
    }

    // ---- Options (acceptance 2) ----

    @Test
    fun thePickerOffersFreeAndOwnedAndLocksPaidAndHidesRetired() = runTest {
        hasProfile()
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        assertTrue(vm.state.value.avatarPickerOpen)
        assertTrue(vm.state.value.avatarOptionsLoaded)
        assertEquals(
            listOf(
                CosmeticOption("avatar_free_bean", "Bean Bandit", isFree = true, isLocked = false),
                CosmeticOption("avatar_free_cloud", "Cloud Nine", isFree = true, isLocked = false),
                CosmeticOption("avatar_king", "The Gas King", isFree = false, isLocked = true),
                CosmeticOption("avatar_crown", "Crown Jewel", isFree = false, isLocked = false),
            ),
            vm.state.value.avatarOptions,
        )
    }

    @Test
    fun thePickerWaitsForTheCatalogAndTheOwnedSet() = runTest {
        cosmetics.owned.value = null
        hasProfile()
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        assertFalse(vm.state.value.avatarOptionsLoaded)
        vm.onAction(ProfileAction.AvatarTapped("avatar_free_cloud"))
        assertEquals(emptyList(), profiles.avatarUpdates)

        cosmetics.owned.value = emptySet()
        assertTrue(vm.state.value.avatarOptionsLoaded)
    }

    @Test
    fun withNothingUsableThePickerFallsBackToTheStarters() = runTest {
        cosmetics.catalog.value = listOf(king)
        hasProfile()
        val vm = viewModel()

        assertEquals(listOf("avatar_free_bean", "avatar_free_cloud"), vm.state.value.avatarOptions.map { it.id })
    }

    // ---- Choosing (acceptance 3) ----

    @Test
    fun aDifferentUsableAvatarIsWornOnceAndClosesThePicker() = runTest {
        hasProfile()
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        vm.onAction(ProfileAction.AvatarTapped("avatar_crown"))

        assertEquals(listOf("u1" to "avatar_crown"), profiles.avatarUpdates)
        assertFalse(vm.state.value.avatarPickerOpen)
        assertEquals("Crown Jewel", vm.state.value.header.avatarName) // the cache shows it at once
    }

    @Test
    fun theCurrentAvatarJustClosesThePicker() = runTest {
        hasProfile()
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        vm.onAction(ProfileAction.AvatarTapped("avatar_free_bean"))

        assertEquals(emptyList(), profiles.avatarUpdates)
        assertFalse(vm.state.value.avatarPickerOpen)
    }

    @Test
    fun aLockedAvatarOpensTheUnlockSheetAndWritesNothing() = runTest {
        hasProfile()
        val vm = viewModel()
        val events = recording(vm)
        vm.onAction(ProfileAction.EditAvatar)

        vm.onAction(ProfileAction.AvatarTapped("avatar_king"))

        assertEquals(listOf<ProfileEvent>(ProfileEvent.OpenUnlock(UnlockTarget.Item("avatar_king"))), events)
        assertEquals(emptyList(), profiles.avatarUpdates)
        assertTrue(vm.state.value.avatarPickerOpen)
    }

    @Test
    fun anUnlockedAvatarIsWorn() = runTest {
        hasProfile()
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        vm.onAction(ProfileAction.AvatarUnlocked("avatar_king"))

        assertEquals(listOf("u1" to "avatar_king"), profiles.avatarUpdates)
        assertFalse(vm.state.value.avatarPickerOpen)
    }

    @Test
    fun anIdOutsideTheOptionsOrAClosedPickerWritesNothing() = runTest {
        hasProfile()
        val vm = viewModel()

        vm.onAction(ProfileAction.AvatarTapped("avatar_free_cloud")) // picker closed
        vm.onAction(ProfileAction.EditAvatar)
        vm.onAction(ProfileAction.AvatarTapped("avatar_old")) // retired, not offered
        vm.onAction(ProfileAction.AvatarTapped("sound_free_classic"))

        assertEquals(emptyList(), profiles.avatarUpdates)
    }

    @Test
    fun aRefusedWriteShowsTheErrorAndKeepsThePickerOpen() = runTest {
        profiles.avatarUpdateError = AppError.ValidationFailed("avatar_id")
        hasProfile()
        val vm = viewModel()
        val events = recording(vm)
        vm.onAction(ProfileAction.EditAvatar)

        vm.onAction(ProfileAction.AvatarTapped("avatar_free_cloud"))

        assertEquals(listOf<ProfileEvent>(ProfileEvent.ShowMessage(AppError.ValidationFailed("avatar_id"))), events)
        assertTrue(vm.state.value.avatarPickerOpen)
    }

    @Test
    fun dismissingThePickerClosesIt() = runTest {
        hasProfile()
        val vm = viewModel()
        vm.onAction(ProfileAction.EditAvatar)

        vm.onAction(ProfileAction.DismissAvatarPicker)

        assertFalse(vm.state.value.avatarPickerOpen)
    }

    // ---- Link, Wardrobe, Settings (STORY-01-02-04, -06-02, -07-01) ----

    @Test
    fun onlyAGuestIsOfferedTheLink() = runTest {
        assertTrue(viewModel().state.value.canLink)

        sessions.set(SessionState.Active("u2", LINKED, AgeBand.ADULT))
        assertFalse(viewModel().state.value.canLink)

        sessions.set(SessionState.Loading)
        assertFalse(viewModel().state.value.canLink)
    }

    @Test
    fun theCollectionCardOpensTheStoreForGuestsAndLinkedUsers() = runTest {
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.CollectionStore)
        sessions.set(guest.copy(kind = LINKED))
        vm.onAction(ProfileAction.CollectionStore)

        assertEquals(listOf<ProfileEvent>(ProfileEvent.OpenWardrobe, ProfileEvent.OpenWardrobe), events)
        assertEquals(2, tracked.count { it == AnalyticsEvent.CollectionTapped(AnalyticsEvent.CollectionTarget.STORE) })
    }

    @Test
    fun aSuccessfulLinkAnnouncesItAndHidesTheCard() = runTest {
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.LinkGoogle)

        assertEquals(listOf<ProfileEvent>(ProfileEvent.Linked), events)
        assertFalse(vm.state.value.linking)
        assertFalse(vm.state.value.canLink) // the session itself turned LINKED, same uid
        assertEquals(SessionState.Active("u1", LINKED, AgeBand.ADULT), sessions.session.value)
    }

    @Test
    fun linkingKeepsTheHeader() = runTest {
        hasProfile()
        val vm = viewModel()

        vm.onAction(ProfileAction.LinkGoogle)

        assertEquals("Zesty Tuba 12", vm.state.value.header.displayName)
        assertEquals(listOf("u1"), stats.subscriptions) // same uid: no resubscribe
    }

    @Test
    fun cancellingIsSilentAndReEnablesTheCard() = runTest {
        sessions.linkResult = AppResult.Success(LinkOutcome.CANCELLED)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.LinkGoogle)

        assertEquals(emptyList(), events)
        assertFalse(vm.state.value.linking)
        assertTrue(vm.state.value.canLink)
    }

    @Test
    fun aGoogleAccountThatIsAlreadyTakenIsATypedConflict() = runTest {
        sessions.linkResult = AppResult.Failure(AppError.Conflict)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.LinkGoogle)

        assertEquals(listOf<ProfileEvent>(ProfileEvent.LinkConflict), events)
        assertTrue(vm.state.value.canLink) // still a guest
    }

    @Test
    fun offlineShowsAMessageAndARetryWorks() = runTest {
        sessions.linkResult = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.LinkGoogle)
        assertEquals(listOf<ProfileEvent>(ProfileEvent.ShowMessage(AppError.NetworkUnavailable)), events)
        assertFalse(vm.state.value.linking)

        sessions.linkResult = AppResult.Success(LinkOutcome.LINKED)
        vm.onAction(ProfileAction.LinkGoogle)
        assertEquals(ProfileEvent.Linked, events.last())
        assertEquals(2, sessions.linkRequests)
    }

    @Test
    fun aSecondTapWhileLinkingIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        sessions.linkGate = gate
        val vm = viewModel()

        vm.onAction(ProfileAction.LinkGoogle)
        assertTrue(vm.state.value.linking)
        vm.onAction(ProfileAction.LinkGoogle)
        assertEquals(1, sessions.linkRequests)

        gate.complete(Unit)
        assertFalse(vm.state.value.linking)
    }

    // The telemetry switch moved to Settings (STORY-01-07-01): see SettingsViewModelTest.
    @Test
    fun theSettingsCardOpensSettingsForGuestsAndLinkedUsers() = runTest {
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.OpenSettings)
        sessions.set(guest.copy(kind = LINKED))
        vm.onAction(ProfileAction.OpenSettings)

        assertEquals(listOf<ProfileEvent>(ProfileEvent.OpenSettings, ProfileEvent.OpenSettings), events)
    }
}

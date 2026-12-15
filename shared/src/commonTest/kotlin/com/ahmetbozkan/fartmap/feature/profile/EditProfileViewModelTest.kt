package com.ahmetbozkan.fartmap.feature.profile

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.DisplayNameRules
import com.ahmetbozkan.fartmap.core.domain.profile.NameProblem
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileEdit
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.RenameGuard
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.LINKED
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeBannedTermsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.ProfileField
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.profile.presentation.EditProfileAction
import com.ahmetbozkan.fartmap.feature.profile.presentation.EditProfileEvent
import com.ahmetbozkan.fartmap.feature.profile.presentation.EditProfileViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** `16-my-profile/screens/edit-profile.md` decisions 1–8. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditProfileViewModelTest {
    private val sessions = InMemorySessionRepository(SessionState.Active("u1", LINKED, AgeBand.ADULT))
    private val profiles = FakeProfileRepository()
    private val bean = CosmeticItem("avatar_free_bean", CosmeticType.AVATAR, "Bean Bandit", true, true, 10)
    private val cloud = CosmeticItem("avatar_free_cloud", CosmeticType.AVATAR, "Cloud Nine", true, true, 20)
    private val king = CosmeticItem("avatar_king", CosmeticType.AVATAR, "The Gas King", false, true, 30)
    private val cosmetics = FakeCosmeticRepository(catalog = listOf(bean, cloud, king), owned = emptySet())
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val now = Instant.parse("2026-12-15T12:00:00Z")
    private val today = DisplayNameRules.dayIndex(now.toEpochMilliseconds())
    private val clock = object : Clock {
        override fun now(): Instant = now
    }

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = EditProfileViewModel(
        sessions = sessions,
        profiles = profiles,
        cosmetics = cosmetics,
        bannedTerms = FakeBannedTermsRepository(listOf("stinkbomb")),
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        clock = clock,
        random = Random(1),
    )

    private fun opened(): EditProfileViewModel {
        profiles.publicProfiles.value = mapOf("u1" to PublicProfile("Zesty Tuba 12", "avatar_free_bean"))
        return viewModel().also { it.onAction(EditProfileAction.Open) }
    }

    private fun TestScope.recording(vm: EditProfileViewModel): List<EditProfileEvent> {
        val events = mutableListOf<EditProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun openingStartsFromTheCurrentNameAndAvatar() = runTest {
        val vm = opened()
        val state = vm.state.value

        assertTrue(state.ready)
        assertEquals("Zesty Tuba 12", state.name)
        assertEquals("avatar_free_bean", state.selectedAvatar)
        assertTrue(state.avatarsLoaded)
        assertEquals(listOf("avatar_free_bean", "avatar_free_cloud", "avatar_king"), state.avatarOptions.map { it.id })
        assertFalse(state.dirty)
        assertFalse(state.canSave)
    }

    @Test
    fun withoutAProfileTheSheetIsNotReady() = runTest {
        val vm = viewModel()
        vm.onAction(EditProfileAction.Open)
        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))

        assertFalse(vm.state.value.ready)
        assertEquals("", vm.state.value.name)
        assertFalse(vm.state.value.canSave)
    }

    @Test
    fun aProfileArrivingAfterOpeningFillsTheSheet() = runTest {
        val vm = viewModel()
        vm.onAction(EditProfileAction.Open)
        assertFalse(vm.state.value.ready)

        profiles.publicProfiles.value = mapOf("u1" to PublicProfile("Zesty Tuba 12", "avatar_free_bean"))

        assertTrue(vm.state.value.ready)
        assertEquals("Zesty Tuba 12", vm.state.value.name)
    }

    @Test
    fun anInvalidNameShowsTheProblemAndBlocksSave() = runTest {
        val vm = opened()

        vm.onAction(EditProfileAction.NameChanged("Yo"))
        assertEquals(NameProblem.TOO_SHORT, vm.state.value.nameProblem)
        assertFalse(vm.state.value.canSave)

        vm.onAction(EditProfileAction.NameChanged("a".repeat(25)))
        assertEquals(NameProblem.TOO_LONG, vm.state.value.nameProblem)

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        assertNull(vm.state.value.nameProblem)
        assertTrue(vm.state.value.canSave)
    }

    @Test
    fun aBannedNameIsBlockedInTheApp() = runTest {
        val vm = opened()

        vm.onAction(EditProfileAction.NameChanged("Lord Stinkbomb"))

        assertEquals(NameProblem.BANNED, vm.state.value.nameProblem)
        assertFalse(vm.state.value.canSave)
    }

    @Test
    fun shuffleFillsAValidGeneratedName() = runTest {
        val vm = opened()

        vm.onAction(EditProfileAction.ShuffleName)

        assertNull(DisplayNameRules.validate(vm.state.value.name))
        assertNull(vm.state.value.nameProblem)
    }

    @Test
    fun aLockedAvatarOpensTheUnlockSheetAndUnlockingSelectsIt() = runTest {
        val vm = opened()
        val events = recording(vm)

        vm.onAction(EditProfileAction.AvatarTapped("avatar_king"))
        assertEquals(listOf<EditProfileEvent>(EditProfileEvent.OpenUnlock(UnlockTarget.Item("avatar_king"))), events)
        assertEquals("avatar_free_bean", vm.state.value.selectedAvatar)

        vm.onAction(EditProfileAction.AvatarUnlocked("avatar_king"))
        assertEquals("avatar_king", vm.state.value.selectedAvatar)
    }

    @Test
    fun anAvatarIsOnlySelectedUntilSave() = runTest {
        val vm = opened()

        vm.onAction(EditProfileAction.AvatarTapped("avatar_free_cloud"))
        vm.onAction(EditProfileAction.AvatarTapped("avatar_unknown"))

        assertEquals("avatar_free_cloud", vm.state.value.selectedAvatar)
        assertEquals(emptyList(), profiles.saves)
        assertEquals(emptyList(), profiles.avatarUpdates)
    }

    @Test
    fun savingSendsOnlyTheChangesAndTracksEachField() = runTest {
        val vm = opened()
        val events = recording(vm)
        profiles.renameGuard.value = RenameGuard(today, 1)

        vm.onAction(EditProfileAction.NameChanged(" Captain Toot "))
        vm.onAction(EditProfileAction.AvatarTapped("avatar_free_cloud"))
        vm.onAction(EditProfileAction.Save)

        assertEquals(
            listOf("u1" to ProfileEdit("Captain Toot", "avatar_free_cloud", RenameGuard(today, 1), today)),
            profiles.saves,
        )
        assertEquals(
            listOf<AnalyticsEvent>(
                AnalyticsEvent.ProfileEdited(ProfileField.NAME),
                AnalyticsEvent.ProfileEdited(ProfileField.AVATAR)
            ),
            tracked,
        )
        assertEquals(listOf<EditProfileEvent>(EditProfileEvent.Saved("Captain Toot")), events)
        assertFalse(vm.state.value.saving)
    }

    @Test
    fun anAvatarOnlySaveSendsNoName() = runTest {
        val vm = opened()

        vm.onAction(EditProfileAction.AvatarTapped("avatar_free_cloud"))
        vm.onAction(EditProfileAction.Save)

        assertEquals(listOf("u1" to ProfileEdit(null, "avatar_free_cloud", null, today)), profiles.saves)
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.ProfileEdited(ProfileField.AVATAR)), tracked)
    }

    @Test
    fun theSheetSpinsWhileTheServerAnswers() = runTest {
        val vm = opened()
        val gate = CompletableDeferred<Unit>()
        profiles.saveGate = gate

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.Save)
        assertTrue(vm.state.value.saving)
        assertFalse(vm.state.value.canSave)
        vm.onAction(EditProfileAction.Close) // ignored while saving
        assertFalse(vm.state.value.discardAsk)

        gate.complete(Unit)
        assertFalse(vm.state.value.saving)
    }

    @Test
    fun aFailedSaveKeepsTheSheetOpenAndTracksNothing() = runTest {
        val vm = opened()
        val events = recording(vm)
        profiles.saveResult = AppResult.Failure(AppError.Timeout)

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.Save)

        assertTrue(vm.state.value.saveFailed)
        assertEquals("Captain Toot", vm.state.value.name)
        assertEquals(emptyList(), events)
        assertEquals(emptyList(), tracked)
    }

    @Test
    fun aRenameRefusedAfterAnotherDeviceUsedTheLimitLocksTheName() = runTest {
        val vm = opened()
        profiles.saveResult = AppResult.Failure(AppError.PermissionDenied)
        val gate = CompletableDeferred<Unit>()
        profiles.saveGate = gate

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.Save)
        profiles.renameGuard.value = RenameGuard(today, 3) // the server's guard arrives
        gate.complete(Unit)

        assertTrue(vm.state.value.nameLocked)
        assertEquals("Zesty Tuba 12", vm.state.value.name)
        assertFalse(vm.state.value.saveFailed)
    }

    @Test
    fun aRefusalWithRenamesLeftIsTheGenericFailure() = runTest {
        val vm = opened()
        profiles.saveResult = AppResult.Failure(AppError.PermissionDenied)

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.AvatarTapped("avatar_free_cloud"))
        vm.onAction(EditProfileAction.Save)

        assertTrue(vm.state.value.saveFailed)
        assertNull(vm.state.value.nameProblem)
        assertTrue(vm.state.value.canSave) // retry stays possible
    }

    @Test
    fun aSecondTapWhileSavingSendsNothing() = runTest {
        val vm = opened()
        profiles.saveGate = CompletableDeferred()

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.Save)
        vm.onAction(EditProfileAction.Save)
        vm.onAction(EditProfileAction.NameChanged("Other Name"))

        assertEquals(1, profiles.saves.size)
        assertEquals("Captain Toot", vm.state.value.name)
    }

    @Test
    fun reconnectingLetsSaveRunWithoutReopening() = runTest {
        network.online = false
        val vm = opened()
        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        assertTrue(vm.state.value.canSave) // the button stays tappable; Save re-checks

        network.online = true
        vm.onAction(EditProfileAction.Save)

        assertEquals(1, profiles.saves.size)
        assertTrue(vm.state.value.online)
    }

    @Test
    fun withNoRenamesLeftTheNameIsLockedButTheAvatarCanStillBeSaved() = runTest {
        profiles.renameGuard.value = RenameGuard(today, 3)
        val vm = opened()

        assertTrue(vm.state.value.nameLocked)
        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        assertEquals("Zesty Tuba 12", vm.state.value.name)

        vm.onAction(EditProfileAction.AvatarTapped("avatar_free_cloud"))
        assertTrue(vm.state.value.canSave)
    }

    @Test
    fun yesterdaysRenamesDoNotCount() = runTest {
        profiles.renameGuard.value = RenameGuard(today - 1, 3)
        val vm = opened()

        assertEquals(3, vm.state.value.renamesLeft)
        assertFalse(vm.state.value.nameLocked)
    }

    @Test
    fun offlineBlocksSave() = runTest {
        network.online = false
        val vm = opened()
        assertFalse(vm.state.value.online)

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.Save)
        assertEquals(emptyList(), profiles.saves)

        network.online = true
        vm.onAction(EditProfileAction.Save)
        assertEquals(1, profiles.saves.size)
    }

    @Test
    fun closingWithChangesAsksFirst() = runTest {
        val vm = opened()
        val events = recording(vm)

        vm.onAction(EditProfileAction.NameChanged("Captain Toot"))
        vm.onAction(EditProfileAction.Close)
        assertTrue(vm.state.value.discardAsk)
        assertEquals(emptyList(), events)

        vm.onAction(EditProfileAction.KeepEditing)
        assertFalse(vm.state.value.discardAsk)
        assertEquals("Captain Toot", vm.state.value.name)

        vm.onAction(EditProfileAction.Close)
        vm.onAction(EditProfileAction.ConfirmDiscard)
        assertEquals(listOf<EditProfileEvent>(EditProfileEvent.Dismiss), events)
    }

    @Test
    fun closingWithoutChangesJustCloses() = runTest {
        val vm = opened()
        val events = recording(vm)

        vm.onAction(EditProfileAction.Close)

        assertFalse(vm.state.value.discardAsk)
        assertEquals(listOf<EditProfileEvent>(EditProfileEvent.Dismiss), events)
    }

    @Test
    fun reopeningStartsFresh() = runTest {
        val vm = opened()
        vm.onAction(EditProfileAction.NameChanged("Yo"))

        vm.onAction(EditProfileAction.Open)

        assertEquals("Zesty Tuba 12", vm.state.value.name)
        assertNull(vm.state.value.nameProblem)
    }
}

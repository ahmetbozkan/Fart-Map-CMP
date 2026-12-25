package com.ahmetbozkan.fartmap.feature.profile

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowGate
import com.ahmetbozkan.fartmap.core.domain.follow.FollowOutcome
import com.ahmetbozkan.fartmap.core.domain.follow.FollowState
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStats
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.safety.ReportReason
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeAuthorFartsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePublicStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowButton
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowConfirm
import com.ahmetbozkan.fartmap.feature.profile.presentation.LookSheet
import com.ahmetbozkan.fartmap.feature.profile.presentation.StreakHint
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfileAction
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfileEvent
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfilePage
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfileViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserSafetyStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Someone's profile (`18-other-profiles/screens/someone-profile.md`): decisions 2–14 against fakes. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserProfileViewModelTest {
    private val viewer = SessionState.Active("me", SessionState.Kind.LINKED, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(viewer)
    private val profiles = FakeProfileRepository()
    private val follows = FakeFollowRepository()
    private val stats = FakePublicStatsRepository()
    private val farts = FakeAuthorFartsRepository()
    private val safety = FakeSafetyRepository().apply { startBlocked() }
    private val king = CosmeticItem("avatar_king", CosmeticType.AVATAR, "The Gas King", false, true, 30)
    private val bean = CosmeticItem("avatar_free_bean", CosmeticType.AVATAR, "Bean Bandit", true, true, 10)
    private val cosmetics = FakeCosmeticRepository(catalog = listOf(king, bean), owned = emptySet())
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val logs = mutableListOf<LogRecord>()
    private val clock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-12-17T12:00:00Z")
    }

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        source: AnalyticsEvent.ProfileSource = AnalyticsEvent.ProfileSource.MAP_SHEET,
        trackView: Boolean = true,
    ) = UserProfileViewModel(
        targetUid = TARGET,
        source = source,
        trackView = trackView,
        sessions = sessions,
        profiles = profiles,
        follows = follows,
        publicStats = stats,
        authorFarts = farts,
        safety = safety,
        cosmetics = cosmetics,
        analytics = AnalyticsTracker { tracked += it },
        network = network,
        logger = Logger(listOf(LogSink { logs += it })),
        clock = clock,
        zone = TimeZone.UTC,
    )

    private fun hasProfile(avatar: String? = "avatar_king") {
        profiles.publicProfiles.value = profiles.publicProfiles.value + (TARGET to PublicProfile("Zesty Tuba 12", avatar))
    }

    private fun gate(gate: FollowGate) {
        follows.gates[TARGET] = AppResult.Success(gate)
    }

    private fun fart(id: String, visibility: VisibilityMode = VisibilityMode.PUBLIC) = MapFart(
        id = id, authorUid = TARGET, lat = 0.0, lng = 0.0, flavorLevel = 2, timestampEpochMs = 0,
        visibility = visibility, description = null, intensity = 0.5, reactionCount = 0,
    )

    private fun TestScope.recording(vm: UserProfileViewModel): List<UserProfileEvent> {
        val events = mutableListOf<UserProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    // ---- The page ----

    @Test
    fun aSupporterHasTheBadgeAndOthersDont() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel(AnalyticsEvent.ProfileSource.PUSH)
        assertFalse(vm.state.value.header.isSupporter)

        val plain = checkNotNull(profiles.publicProfiles.value[TARGET])
        profiles.publicProfiles.value += TARGET to plain.copy(isSupporter = true)
        assertTrue(vm.state.value.header.isSupporter)
    }

    @Test
    fun anAdultSeesFollowTheirPublicFartsAndTheViewIsTracked() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        farts.results[null] = AppResult.Success(OwnFartsPage(listOf(fart("f1")), next = null))
        follows.counts.value = mapOf(TARGET to FollowCounts(followers = 42, following = 17))

        val vm = viewModel(AnalyticsEvent.ProfileSource.PUSH)

        val state = vm.state.value
        assertEquals(UserProfilePage.READY, state.page)
        assertEquals("Zesty Tuba 12", state.header.displayName)
        assertEquals("The Gas King", state.header.avatarName)
        assertEquals(FollowCounts(42, 17), state.counts)
        assertEquals(FollowButton.FOLLOW, state.button)
        assertEquals(listOf("f1"), state.farts.rows.map { it.id })
        assertFalse(farts.requests.single().includeFollowers)
        assertTrue(AnalyticsEvent.ProfileViewed(AnalyticsEvent.ProfileSource.PUSH) in tracked)
    }

    @Test
    fun backFromOneOfTheirFartsIsNotANewView() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)

        viewModel(trackView = false)

        assertTrue(tracked.none { it is AnalyticsEvent.ProfileViewed })
    }

    @Test
    fun nothingShowsUntilTheBlockListIsKnown() = runTest {
        safety.resetReplay()
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel()

        assertEquals(UserProfilePage.LOADING, vm.state.value.page)
        assertTrue(farts.requests.isEmpty())

        safety.emitBlocked(TARGET)

        assertEquals(UserProfilePage.BLOCKED, vm.state.value.page)
        assertTrue(farts.requests.isEmpty())
    }

    @Test
    fun theirFollowingCountOpensOnlyWhenTheyOptedInAndTheRulesAllowIt() = runTest {
        profiles.publicProfiles.value = mapOf(TARGET to PublicProfile("Zesty Tuba 12", followingListPublic = true))
        gate(FollowGate.OPEN)
        val vm = viewModel()
        val events = recording(vm)
        assertTrue(vm.state.value.followingOpen)

        vm.onAction(UserProfileAction.OpenFollowing)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.OpenFollowing), events)

        // An adult on a teen, or a block: the list read would be refused, so the count stays plain.
        gate(FollowGate.NONE)
        assertFalse(viewModel().state.value.followingOpen)
        // Not opted in.
        profiles.publicProfiles.value = mapOf(TARGET to PublicProfile("Zesty Tuba 12"))
        gate(FollowGate.OPEN)
        assertFalse(viewModel().state.value.followingOpen)
    }

    @Test
    fun aTeenViewingATeenGetsRequest() = runTest {
        sessions.set(viewer.copy(ageBand = AgeBand.TEEN))
        hasProfile()
        gate(FollowGate.REQUEST)

        assertEquals(FollowButton.REQUEST, viewModel().state.value.button)
    }

    @Test
    fun aGateOfNoneHidesTheButtonAndNeverQueriesTheirFarts() = runTest {
        hasProfile()
        gate(FollowGate.NONE)

        val state = viewModel().state.value

        assertEquals(UserProfilePage.READY, state.page)
        assertEquals(FollowButton.HIDDEN, state.button)
        assertTrue(state.nothingPublic)
        assertTrue(farts.requests.isEmpty())
    }

    @Test
    fun anUnreadableGateHidesTheButtonButStillListsPublicFarts() = runTest {
        hasProfile()
        follows.gates[TARGET] = AppResult.Failure(AppError.Timeout)

        val state = viewModel().state.value

        assertEquals(FollowButton.HIDDEN, state.button)
        assertFalse(state.nothingPublic)
        assertEquals(1, farts.requests.size)
        assertEquals("gate_read_failed", logs.single().eventName)
    }

    @Test
    fun aRefusedListSaysNothingPublicWithoutSayingWhy() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        farts.results[null] = AppResult.Failure(AppError.PermissionDenied)

        val state = viewModel().state.value

        assertTrue(state.nothingPublic)
        assertFalse(state.farts.firstFailed)
    }

    @Test
    fun aFailedFirstPageOffersRetry() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        farts.results[null] = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = viewModel()
        assertTrue(vm.state.value.farts.firstFailed)

        farts.results[null] = AppResult.Success(OwnFartsPage(listOf(fart("f1")), next = null))
        vm.onAction(UserProfileAction.RetryFarts)

        assertEquals(listOf("f1"), vm.state.value.farts.rows.map { it.id })
    }

    @Test
    fun olderPagesLoadAfterTheCursor() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val cursor = OwnFartsCursor(1, "f1")
        farts.results[null] = AppResult.Success(OwnFartsPage(listOf(fart("f1")), next = cursor))
        farts.results[cursor] = AppResult.Success(OwnFartsPage(listOf(fart("f2")), next = null))
        val vm = viewModel()

        vm.onAction(UserProfileAction.LoadMore)

        assertEquals(listOf("f1", "f2"), vm.state.value.farts.rows.map { it.id })
        assertTrue(vm.state.value.farts.endReached)
    }

    @Test
    fun aMissingProfileHasLeftTheBuildingOnlineAndFailsOffline() = runTest {
        profiles.publicProfiles.value = mapOf(TARGET to null)
        gate(FollowGate.NONE)
        assertEquals(UserProfilePage.NOT_AVAILABLE, viewModel().state.value.page)

        network.online = false
        assertEquals(UserProfilePage.FAILED, viewModel().state.value.page)
    }

    @Test
    fun noProfileInTimeFailsAndRetryTriesAgain() = runTest {
        gate(FollowGate.OPEN)
        val vm = viewModel()
        assertEquals(UserProfilePage.LOADING, vm.state.value.page)

        advanceTimeBy(UserProfileViewModel.PROFILE_TIMEOUT + 1.seconds)
        assertEquals(UserProfilePage.FAILED, vm.state.value.page)

        vm.onAction(UserProfileAction.Retry)
        hasProfile()
        assertEquals(UserProfilePage.READY, vm.state.value.page)
    }

    @Test
    fun theStreakLineIsTheCalmOneForOthers() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel()

        stats.stats.value = mapOf(TARGET to PublicStatsUpdate.Loaded(PublicStats(fartsLogged = 3)))
        assertEquals(StreakHint.OTHER_NEW, vm.state.value.stats?.hint)

        val lapsed = PublicStats(
            fartsLogged = 9,
            currentStreak = 4,
            bestStreak = 6,
            lastStreakDay = LocalDate(2026, 12, 1)
        )
        stats.stats.value = mapOf(TARGET to PublicStatsUpdate.Loaded(lapsed))
        assertEquals(0, vm.state.value.stats?.streak)
        assertEquals(StreakHint.OTHER_LAPSED, vm.state.value.stats?.hint)

        val alive = PublicStats(
            currentStreak = 4,
            bestStreak = 6,
            lastStreakDay = LocalDate(2026, 12, 17),
            countryCount = 2
        )
        stats.stats.value = mapOf(TARGET to PublicStatsUpdate.Loaded(alive))
        assertEquals(4, vm.state.value.stats?.streak)
        assertEquals(StreakHint.NONE, vm.state.value.stats?.hint)
        assertEquals(2, vm.state.value.stats?.countryCount)
    }

    // ---- Follow (decisions 2 and 3) ----

    @Test
    fun followingTurnsTheButtonAndReloadsTheirFartsWithFriendsOnlyOnes() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel()

        vm.onAction(UserProfileAction.FollowTapped)

        assertEquals(FollowButton.FOLLOWING, vm.state.value.button)
        assertFalse(vm.state.value.followBusy)
        assertEquals(listOf(false, true), farts.requests.map { it.includeFollowers })
        assertTrue(AnalyticsEvent.FollowCreated(AnalyticsEvent.FollowPath.OPEN) in tracked)
    }

    @Test
    fun aTeenRequestIsTrackedAsARequest() = runTest {
        sessions.set(viewer.copy(ageBand = AgeBand.TEEN))
        hasProfile()
        gate(FollowGate.REQUEST)
        follows.followResult = AppResult.Success(FollowOutcome.REQUESTED)
        val vm = viewModel()

        vm.onAction(UserProfileAction.FollowTapped)

        assertEquals(FollowButton.REQUESTED, vm.state.value.button)
        assertTrue(AnalyticsEvent.FollowCreated(AnalyticsEvent.FollowPath.REQUEST) in tracked)
    }

    @Test
    fun unfollowAsksFirstThenUnfollowsSilently() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        follows.edges.value = mapOf(("me" to TARGET) to FollowState.FOLLOWING)
        val vm = viewModel()

        vm.onAction(UserProfileAction.FollowTapped)
        assertEquals(FollowConfirm.UNFOLLOW, vm.state.value.confirm)
        assertTrue("unfollow:$TARGET" !in follows.calls)

        vm.onAction(UserProfileAction.ConfirmFollowChange)

        assertEquals(FollowButton.FOLLOW, vm.state.value.button)
        assertEquals(null, vm.state.value.confirm)
        assertTrue(AnalyticsEvent.Unfollowed in tracked)
        // Friends-only farts leave the list with the follow.
        assertEquals(listOf(true, false), farts.requests.map { it.includeFollowers })
    }

    @Test
    fun cancellingARequestIsTrackedAsCancelled() = runTest {
        hasProfile()
        gate(FollowGate.REQUEST)
        follows.edges.value = mapOf(("me" to TARGET) to FollowState.REQUESTED)
        val vm = viewModel()

        vm.onAction(UserProfileAction.FollowTapped)
        assertEquals(FollowConfirm.CANCEL_REQUEST, vm.state.value.confirm)
        vm.onAction(UserProfileAction.ConfirmFollowChange)

        assertEquals(FollowButton.REQUEST, vm.state.value.button)
        assertTrue(
            AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.CANCELLED) in tracked,
        )
    }

    @Test
    fun offlineAFollowTapSaysItNeedsAConnection() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel()
        val events = recording(vm)
        network.online = false

        vm.onAction(UserProfileAction.FollowTapped)

        assertEquals(
            listOf<UserProfileEvent>(UserProfileEvent.FollowFailed(AppError.NetworkUnavailable, false)),
            events
        )
        assertTrue(follows.calls.none { it.startsWith("follow:") })
    }

    @Test
    fun aRefusedFollowOffersRetryAndReadsTheGateAgain() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        follows.followResult = AppResult.Failure(AppError.PermissionDenied)
        val vm = viewModel()
        val events = recording(vm)
        gate(FollowGate.NONE)

        vm.onAction(UserProfileAction.FollowTapped)

        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.FollowFailed(AppError.PermissionDenied, true)), events)
        assertEquals(FollowButton.HIDDEN, vm.state.value.button)
    }

    // ---- Report, block, unblock (decisions 8 and 9) ----

    @Test
    fun reportingAPersonThenBlockingThem() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel()

        vm.onAction(UserProfileAction.OpenReport)
        vm.onAction(UserProfileAction.SubmitReport) // no reason yet: nothing sent
        assertTrue(safety.userReports.isEmpty())
        vm.onAction(UserProfileAction.PickReason(ReportReason.HARASSMENT))
        vm.onAction(UserProfileAction.SubmitReport)

        assertEquals(listOf(TARGET to ReportReason.HARASSMENT), safety.userReports)
        assertEquals(UserSafetyStep.REPORT_SENT, vm.state.value.safety)
        assertTrue(
            AnalyticsEvent.ReportSubmitted(AnalyticsEvent.SafetyTarget.USER, ReportReason.HARASSMENT) in tracked,
        )

        vm.onAction(UserProfileAction.BlockAfterReport)
        assertEquals(UserSafetyStep.BLOCK_CONFIRM, vm.state.value.safety)
        vm.onAction(UserProfileAction.ConfirmBlock)

        assertEquals(listOf(TARGET), safety.blocks)
        assertEquals(UserSafetyStep.NONE, vm.state.value.safety)
        assertTrue(AnalyticsEvent.BlockApplied(AnalyticsEvent.SafetyTarget.USER) in tracked)
    }

    @Test
    fun someoneIBlockedShowsTheBlockedCardAndUnblockBringsTheProfileBack() = runTest {
        hasProfile()
        gate(FollowGate.NONE) // the rules deny the gate while blocked
        val vm = viewModel()
        val events = recording(vm)
        safety.emitBlocked(TARGET)
        assertEquals(UserProfilePage.BLOCKED, vm.state.value.page)

        gate(FollowGate.OPEN)
        vm.onAction(UserProfileAction.ConfirmUnblock)
        assertTrue(safety.unblocks.isEmpty(), "nothing before the question")
        vm.onAction(UserProfileAction.OpenUnblock)
        assertEquals(UserSafetyStep.UNBLOCK_CONFIRM, vm.state.value.safety)
        vm.onAction(UserProfileAction.ConfirmUnblock)
        vm.onAction(UserProfileAction.ConfirmUnblock)
        assertEquals(listOf("me" to TARGET), safety.unblocks)
        assertEquals(UserSafetyStep.NONE, vm.state.value.safety)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.Unblocked), events)

        safety.emitBlocked()

        assertEquals(UserProfilePage.READY, vm.state.value.page)
        assertEquals(FollowButton.FOLLOW, vm.state.value.button)
        assertFalse(vm.state.value.nothingPublic)
    }

    @Test
    fun anUnblockLeavesTheBlockedCardWithoutWaitingForASlowGate() = runTest {
        hasProfile()
        gate(FollowGate.NONE)
        val vm = viewModel()
        safety.emitBlocked(TARGET)
        val hold = CompletableDeferred<Unit>()
        follows.gateHold = hold
        gate(FollowGate.OPEN)

        safety.emitBlocked()
        assertEquals(UserProfilePage.READY, vm.state.value.page)
        assertEquals(FollowButton.HIDDEN, vm.state.value.button)
        assertFalse(vm.state.value.nothingPublic, "not known yet")

        hold.complete(Unit)
        assertEquals(FollowButton.FOLLOW, vm.state.value.button)
    }

    @Test
    fun keepBlockedAndAnUnblockElsewhereCloseTheQuestion() = runTest {
        hasProfile()
        val vm = viewModel()
        vm.onAction(UserProfileAction.OpenUnblock)
        assertEquals(UserSafetyStep.NONE, vm.state.value.safety, "only for someone blocked")
        safety.emitBlocked(TARGET)

        vm.onAction(UserProfileAction.OpenUnblock)
        vm.onAction(UserProfileAction.DismissSafety)
        assertEquals(UserSafetyStep.NONE, vm.state.value.safety)
        assertTrue(safety.unblocks.isEmpty())

        vm.onAction(UserProfileAction.OpenUnblock)
        safety.emitBlocked()
        assertEquals(UserSafetyStep.NONE, vm.state.value.safety)
    }

    @Test
    fun someoneBlockedCanStillBeReportedWithoutAnotherBlockOffer() = runTest {
        hasProfile()
        val vm = viewModel()
        safety.emitBlocked(TARGET)

        vm.onAction(UserProfileAction.OpenReport)
        vm.onAction(UserProfileAction.PickReason(ReportReason.HARASSMENT))
        vm.onAction(UserProfileAction.SubmitReport)

        assertEquals(listOf(TARGET to ReportReason.HARASSMENT), safety.userReports)
        assertEquals(UserSafetyStep.REPORT_SENT, vm.state.value.safety)
        assertFalse(vm.state.value.canBlockAfterReport)
        vm.onAction(UserProfileAction.BlockAfterReport)
        assertEquals(UserSafetyStep.REPORT_SENT, vm.state.value.safety)
    }

    // ---- Get this look (decision 11) and the farts list ----

    @Test
    fun aPremiumLookOpensTheStore() = runTest {
        hasProfile(avatar = "avatar_king")
        gate(FollowGate.OPEN)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(UserProfileAction.AvatarTapped)
        assertEquals(LookSheet("avatar_king", "The Gas King", CosmeticStatus.LOCKED), vm.state.value.look)
        vm.onAction(UserProfileAction.WearLook) // locked: never worn from here
        vm.onAction(UserProfileAction.LookInStore)

        assertTrue(profiles.avatarUpdates.isEmpty())
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.OpenStore("avatar_king")), events)
        assertTrue(AnalyticsEvent.LookViewed in tracked)
        assertTrue(AnalyticsEvent.LookTapped(AnalyticsEvent.LookTarget.STORE) in tracked)
    }

    @Test
    fun aFreeLookIsWornAtOnce() = runTest {
        hasProfile(avatar = "avatar_free_bean")
        gate(FollowGate.OPEN)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(UserProfileAction.AvatarTapped)
        vm.onAction(UserProfileAction.WearLook)

        assertEquals(listOf("me" to "avatar_free_bean"), profiles.avatarUpdates)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LookWorn), events)
        assertEquals(null, vm.state.value.look)
    }

    @Test
    fun aRowOpensItsFartAndBackCloses() = runTest {
        hasProfile()
        gate(FollowGate.OPEN)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(UserProfileAction.FartTapped("f1"))
        vm.onAction(UserProfileAction.Back)

        assertEquals(listOf(UserProfileEvent.OpenFart("f1"), UserProfileEvent.Close), events)
    }

    private companion object {
        const val TARGET = "them"
    }
}

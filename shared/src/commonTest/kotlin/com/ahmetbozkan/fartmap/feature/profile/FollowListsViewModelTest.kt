package com.ahmetbozkan.fartmap.feature.profile

import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRequest
import com.ahmetbozkan.fartmap.core.domain.follow.FollowState
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowListsAction
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowListsEvent
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowListsViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowTab
import com.ahmetbozkan.fartmap.feature.profile.presentation.ListConfirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Followers / Following (`18-other-profiles/screens/follow-lists.md`), decisions 1–11 against fakes. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowListsViewModelTest {
    private val adult = SessionState.Active(ME, SessionState.Kind.LINKED, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(adult)
    private val profiles = FakeProfileRepository()
    private val follows = FakeFollowRepository()
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(theirUid: String? = null, tab: FollowTab = FollowTab.FOLLOWERS) = FollowListsViewModel(
        theirUid = theirUid,
        tab = tab,
        sessions = sessions,
        profiles = profiles,
        follows = follows,
        analytics = AnalyticsTracker { tracked += it },
        network = network,
    )

    private fun named(vararg people: Pair<String, String>) {
        profiles.publicProfiles.value = profiles.publicProfiles.value + people.map { (uid, name) -> uid to PublicProfile(name) }
    }

    private fun edge(from: String, to: String, state: FollowState = FollowState.FOLLOWING) {
        follows.edges.value = follows.edges.value + ((from to to) to state)
    }

    private fun TestScope.recording(vm: FollowListsViewModel): List<FollowListsEvent> {
        val events = mutableListOf<FollowListsEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun myFollowersCarryTheirNamesAndAnAdultSeesTeenFansOnlyAsACount() = runTest {
        named(ME to "Gusty Baron 88", "a" to "Zesty Tuba 12", "b" to "Beany Boom 7")
        edge("a", ME)
        edge("b", ME)
        follows.counts.value = mapOf(ME to FollowCounts(followers = 5, following = 0))

        val state = viewModel().state.value

        assertEquals("Gusty Baron 88", state.ownerName)
        assertEquals(listOf("Zesty Tuba 12", "Beany Boom 7"), state.followers.rows.map { it.displayName })
        assertFalse(state.followers.loading)
        assertEquals(3, state.youngFans)
    }

    @Test
    fun aTeenSeesRequestsOnTopAndNoYoungFansLine() = runTest {
        sessions.set(adult.copy(ageBand = AgeBand.TEEN))
        follows.requests.value = mapOf(ME to listOf(FollowRequest("r1", 1L)))
        follows.counts.value = mapOf(ME to FollowCounts(followers = 4))

        val state = viewModel().state.value

        assertEquals(listOf("r1"), state.requests.map { it.uid })
        assertEquals(0, state.youngFans)
        assertTrue(state.viewerTeen)
    }

    @Test
    fun approvingAndDecliningAreTrackedAndDeclineAsksNothing() = runTest {
        sessions.set(adult.copy(ageBand = AgeBand.TEEN))
        follows.requests.value = mapOf(ME to listOf(FollowRequest("r1", 1L), FollowRequest("r2", 2L)))
        val vm = viewModel()

        vm.onAction(FollowListsAction.Approve("r1"))
        vm.onAction(FollowListsAction.Decline("r2"))

        assertEquals(listOf("approve:r1", "decline:r2"), follows.calls)
        assertEquals(null, vm.state.value.confirm)
        assertEquals(
            listOf<AnalyticsEvent>(
                AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.APPROVED),
                AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.DECLINED),
            ),
            tracked,
        )
    }

    @Test
    fun removeAsksFirstThenRemovesSilently() = runTest {
        named("a" to "Zesty Tuba 12")
        edge("a", ME)
        val vm = viewModel()

        vm.onAction(FollowListsAction.RemoveTapped("a"))
        assertEquals(ListConfirm.Remove("a", "Zesty Tuba 12"), vm.state.value.confirm)
        assertTrue(follows.calls.isEmpty())

        vm.onAction(FollowListsAction.ConfirmChange)

        assertEquals(listOf("remove:a"), follows.calls)
        assertTrue(vm.state.value.followers.rows.isEmpty())
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.FollowerRemoved), tracked)
    }

    @Test
    fun myFollowingListsSentRequestsFirstAndEachButtonOpensItsSheet() = runTest {
        sessions.set(adult.copy(ageBand = AgeBand.TEEN))
        named("a" to "Zesty Tuba 12", "t" to "Toady Trumpet 9")
        edge(ME, "a")
        edge(ME, "t", FollowState.REQUESTED)
        val vm = viewModel(tab = FollowTab.FOLLOWING)

        assertEquals(FollowTab.FOLLOWING, vm.state.value.tab)
        assertEquals(listOf("t" to true, "a" to false), vm.state.value.following.rows.map { it.uid to it.requested })

        vm.onAction(FollowListsAction.FollowingTapped("t"))
        assertEquals(ListConfirm.CancelRequest("t", "Toady Trumpet 9"), vm.state.value.confirm)
        vm.onAction(FollowListsAction.ConfirmChange)
        vm.onAction(FollowListsAction.FollowingTapped("a"))
        assertEquals(ListConfirm.Unfollow("a", "Zesty Tuba 12"), vm.state.value.confirm)
        vm.onAction(FollowListsAction.ConfirmChange)

        assertEquals(listOf("unfollow:t", "unfollow:a"), follows.calls)
        assertEquals(
            listOf(
                AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.CANCELLED),
                AnalyticsEvent.Unfollowed,
            ),
            tracked,
        )
    }

    @Test
    fun theSwitchWritesAndIsTracked() = runTest {
        named(ME to "Gusty Baron 88")
        val vm = viewModel(tab = FollowTab.FOLLOWING)

        vm.onAction(FollowListsAction.SetShowWhoIFollow(true))

        assertEquals(listOf(ME to true), profiles.followingListChanges)
        assertTrue(vm.state.value.showWhoIFollow)
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.FollowingListVisibilityChanged(true)), tracked)
    }

    @Test
    fun someoneBothRequestedAndFollowedIsListedOnceAsFollowing() = runTest {
        edge(ME, "a")
        // The fake keys edges by pair, so the stale sent request comes from its own flow: the repository can return both.
        val vm = FollowListsViewModel(
            theirUid = null,
            tab = FollowTab.FOLLOWING,
            sessions = sessions,
            profiles = profiles,
            follows = object : FollowRepository by follows {
                override fun observeSentRequests(viewerUid: String) = flowOf(listOf("a"))
            },
            analytics = AnalyticsTracker { tracked += it },
            network = network,
        )

        assertEquals(listOf("a" to false), vm.state.value.following.rows.map { it.uid to it.requested })
    }

    @Test
    fun aRefusedSwitchOffersRetryAndStaysOff() = runTest {
        named(ME to "Gusty Baron 88")
        profiles.followingListResult = AppResult.Failure(AppError.Timeout)
        val vm = viewModel(tab = FollowTab.FOLLOWING)
        val events = recording(vm)

        vm.onAction(FollowListsAction.SetShowWhoIFollow(true))

        assertFalse(vm.state.value.showWhoIFollow)
        assertEquals(
            listOf<FollowListsEvent>(
                FollowListsEvent.ActionFailed(AppError.Timeout, FollowListsAction.SetShowWhoIFollow(true)),
            ),
            events,
        )
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun noYoungFansLineUntilTheCountArrives() = runTest {
        edge("a", ME)
        val vm = viewModel()
        assertEquals(0, vm.state.value.youngFans)

        follows.counts.value = mapOf(ME to FollowCounts(followers = 3))

        assertEquals(2, vm.state.value.youngFans)
    }

    @Test
    fun offlineAChangeSaysItNeedsAConnection() = runTest {
        named("a" to "Zesty Tuba 12")
        edge("a", ME)
        val vm = viewModel()
        val events = recording(vm)
        network.online = false

        vm.onAction(FollowListsAction.RemoveTapped("a"))
        vm.onAction(FollowListsAction.ConfirmChange)
        vm.onAction(FollowListsAction.Approve("a"))

        assertEquals(
            listOf<FollowListsEvent>(FollowListsEvent.NeedsConnection, FollowListsEvent.NeedsConnection),
            events
        )
        assertTrue(follows.calls.isEmpty())
    }

    @Test
    fun aFailedRemoveOffersRetryThatAsksAgain() = runTest {
        named("a" to "Zesty Tuba 12")
        edge("a", ME)
        follows.writeResult = AppResult.Failure(AppError.Timeout)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(FollowListsAction.RemoveTapped("a"))
        vm.onAction(FollowListsAction.ConfirmChange)

        assertEquals(
            listOf<FollowListsEvent>(
                FollowListsEvent.ActionFailed(AppError.Timeout, FollowListsAction.RemoveTapped("a"))
            ),
            events,
        )
        assertFalse(vm.state.value.followers.rows.single().busy)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun theirListShowsOnlyFollowingWithoutTheViewer() = runTest {
        named("them" to "Zesty Tuba 12", "x" to "Beany Boom 7")
        edge("them", "x")
        edge("them", ME)
        val vm = viewModel(theirUid = "them", tab = FollowTab.FOLLOWERS)

        val state = vm.state.value
        assertFalse(state.mine)
        assertEquals(FollowTab.FOLLOWING, state.tab)
        assertEquals("Zesty Tuba 12", state.ownerName)
        assertEquals(listOf("x"), state.following.rows.map { it.uid })

        vm.onAction(FollowListsAction.RemoveTapped("x"))
        vm.onAction(FollowListsAction.SelectTab(FollowTab.FOLLOWERS))
        assertEquals(null, vm.state.value.confirm)
        assertEquals(FollowTab.FOLLOWING, vm.state.value.tab)
    }

    @Test
    fun aRowOpensThatProfile() = runTest {
        edge("a", ME)
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(FollowListsAction.OpenPerson("a"))
        vm.onAction(FollowListsAction.OpenPerson(ME))
        vm.onAction(FollowListsAction.Back)

        assertEquals(listOf(FollowListsEvent.OpenProfile("a"), FollowListsEvent.Close), events)
    }

    @Test
    fun aListThatNeverArrivesFailsAndRetryTriesAgain() = runTest {
        sessions.set(SessionState.SignedOut)
        val vm = viewModel()
        assertTrue(vm.state.value.followers.loading)

        advanceTimeBy(FollowListsViewModel.LIST_TIMEOUT + 1.seconds)
        assertTrue(vm.state.value.followers.failed)

        vm.onAction(FollowListsAction.Retry)
        // Retrying shows loading again, not the old failure.
        assertTrue(vm.state.value.followers.loading)
        assertFalse(vm.state.value.followers.failed)

        sessions.set(adult)

        assertFalse(vm.state.value.followers.failed)
        assertFalse(vm.state.value.followers.loading)
    }

    private companion object {
        const val ME = "me"
    }
}

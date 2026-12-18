package com.ahmetbozkan.fartmap.feature.feed

import com.ahmetbozkan.fartmap.core.domain.fart.FartFetch
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeFeedRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkOrigin
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.fart.AuthorName
import com.ahmetbozkan.fartmap.core.presentation.fart.DistanceBucket
import com.ahmetbozkan.fartmap.feature.feed.domain.LoadFeed
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedAction
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedEvent
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedPhase
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedState
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedViewModel
import com.ahmetbozkan.fartmap.feature.feed.presentation.NearbyCentre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** The Feed tab's ViewModel (`15-feed/screens/feed.md`). */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    private var now = NOW
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(now)
    }
    private val feed = FakeFeedRepository()
    private val farts = FakeMapFartRepository()
    private val sessions = InMemorySessionRepository(
        SessionState.Active(ME, SessionState.Kind.ANONYMOUS, AgeBand.ADULT),
    )
    private val location = FakeLocationProvider()
    private val lastCamera = LastMapCamera()
    private val preferences = FakePreferencesRepository()
    private val follows = FakeFollowRepository()
    private val profiles = FakeProfileRepository()
    private val safety = FakeSafetyRepository()
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        safety.startBlocked()
        profiles.publicProfiles.value = mapOf(
            "gary" to PublicProfile(displayName = "Gassy Gary"),
            "toot" to PublicProfile(displayName = "  "),
        )
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = FeedViewModel(
        load = LoadFeed(feed, farts),
        sessions = sessions,
        location = location,
        lastCamera = lastCamera,
        preferences = preferences,
        follows = follows,
        profiles = profiles,
        safety = safety,
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        clock = clock,
    )

    private fun TestScope.events(vm: FeedViewModel): List<FeedEvent> {
        val events = mutableListOf<FeedEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun fart(id: String, author: String = "gary", reactions: Int = 0, visibility: VisibilityMode = PUBLIC) =
        MapFart(
            id = id,
            authorUid = author,
            lat = 41.01,
            lng = 28.98,
            flavorLevel = 3,
            timestampEpochMs = NOW - 1_000,
            visibility = visibility,
            reactionCount = reactions,
        )

    private fun page(vararg farts: MapFart, next: OwnFartsCursor? = null) =
        AppResult.Success(OwnFartsPage(farts.toList(), next))

    private fun fullNearby(vararg farts: MapFart, next: OwnFartsCursor? = CURSOR) {
        feed.nearbyResults[NARROW to null] = page(*farts, next = next)
    }

    private fun follow(count: Int) {
        follows.counts.value = mapOf(ME to FollowCounts(following = count))
    }

    @Test
    fun firstOpenWithNoFollowsShowsNearby() = runTest {
        fullNearby(fart("a"))

        val vm = viewModel()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(FeedSegment.NEARBY, state.segment)
        assertEquals(FeedPhase.CONTENT, state.nearby.phase)
        assertEquals(listOf("a"), state.nearby.rows.map { it.fart.id })
        assertTrue(feed.followingRequests.isEmpty(), "Following loads on first view only")
        assertTrue(tracked.contains(AnalyticsEvent.FeedSegmentViewed(FeedSegment.NEARBY, widened = false)))
    }

    @Test
    fun firstOpenWhileFollowingSomeoneShowsFollowing() = runTest {
        follow(2)
        feed.followingResults[null] = page(fart("f", visibility = VisibilityMode.FOLLOWERS))
        farts.fetchResults["f"] = FartFetch.Found(fart("f", reactions = 5), isHidden = false, isRemoved = false)

        val vm = viewModel()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(FeedSegment.FOLLOWING, state.segment)
        assertTrue(state.followsAnyone)
        assertEquals(5, state.following.rows.single().fart.reactionCount, "live counts on Following rows")
        assertTrue(feed.nearbyRequests.isEmpty())
    }

    @Test
    fun theLastUsedSegmentWinsOverTheSmartDefault() = runTest {
        follow(3)
        preferences.savedFeedSegment = FeedSegment.NEARBY

        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(FeedSegment.NEARBY, vm.state.value.segment)
    }

    @Test
    fun switchingSegmentsRemembersItAndLoadsOnlyOnce() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()

        vm.onAction(FeedAction.SegmentSelected(FeedSegment.FOLLOWING))
        advanceUntilIdle()
        vm.onAction(FeedAction.SegmentSelected(FeedSegment.NEARBY))
        advanceUntilIdle()

        assertEquals(FeedSegment.NEARBY, preferences.savedFeedSegment)
        assertEquals(2, preferences.feedSegmentWrites)
        assertEquals(1, feed.followingRequests.size)
        assertEquals(1, feed.nearbyRequests.size, "switching back doesn't reload")
        assertEquals(FeedPhase.EMPTY, vm.state.value.following.phase)
    }

    @Test
    fun withoutLocationNearbyCentresOnTheMapCameraAndNeverAsks() = runTest {
        fullNearby(fart("a"))

        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(NearbyCentre.MAP_CAMERA, vm.state.value.centre)
        assertEquals(0, location.requests, "the Feed asks only from the chip")
        assertNull(vm.state.value.nearby.rows.single().distance, "no distance without a device fix")
    }

    @Test
    fun aGrantedFixCentresNearbyAndGivesDistances() = runTest {
        location.status = LocationPermission.GRANTED
        location.lastKnown = DeviceLocation(41.01, 28.98)
        fullNearby(fart("a"), fart("mine", author = ME))

        val vm = viewModel()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(NearbyCentre.DEVICE, state.centre)
        assertEquals(DistanceBucket.UnderOneKm, state.nearby.rows.first { it.fart.id == "a" }.distance)
        assertNull(state.nearby.rows.first { it.fart.id == "mine" }.distance, "none on your own farts")
    }

    @Test
    fun theLocationChipAsksOnceAndReloadsNearby() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()
        location.status = LocationPermission.NOT_DETERMINED
        location.requestResult = LocationPermission.GRANTED

        vm.onAction(FeedAction.UseMyLocation)
        advanceUntilIdle()

        assertEquals(1, location.requests)
        assertEquals(2, feed.nearbyRequests.size)
    }

    @Test
    fun aBlockedLocationOpensSettingsWithoutReloading() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()
        location.status = LocationPermission.BLOCKED

        vm.onAction(FeedAction.UseMyLocation)
        advanceUntilIdle()

        assertEquals(1, location.settingsOpened)
        assertEquals(1, feed.nearbyRequests.size)
    }

    @Test
    fun aSparseAreaWidensAndSaysSo() = runTest {
        feed.nearbyResults[NARROW to null] = page(fart("a"))
        feed.nearbyResults[WIDE to null] = page(fart("a"), fart("b"))

        val vm = viewModel()
        advanceUntilIdle()

        assertTrue(vm.state.value.widened)
        assertEquals(2, vm.state.value.nearby.rows.size)
        assertTrue(tracked.contains(AnalyticsEvent.FeedSegmentViewed(FeedSegment.NEARBY, widened = true)))
    }

    @Test
    fun loadMoreAppendsTheNextPageWithoutDuplicates() = runTest {
        fullNearby(fart("a"), fart("b"))
        feed.nearbyResults[NARROW to CURSOR] = page(fart("b"), fart("c"))
        val vm = viewModel()
        advanceUntilIdle()

        vm.onAction(FeedAction.LoadMore)
        advanceUntilIdle()

        val list = vm.state.value.nearby
        assertEquals(listOf("a", "b", "c"), list.rows.map { it.fart.id })
        assertNull(list.next)
        vm.onAction(FeedAction.LoadMore)
        advanceUntilIdle()
        assertEquals(2, feed.nearbyRequests.size, "no read past the last page")
    }

    @Test
    fun aFailedNextPageKeepsTheRowsAndOffersRetry() = runTest {
        fullNearby(fart("a"))
        feed.nearbyResults[NARROW to CURSOR] = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = viewModel()
        advanceUntilIdle()

        vm.onAction(FeedAction.LoadMore)
        advanceUntilIdle()

        val list = vm.state.value.nearby
        assertTrue(list.pageFailed)
        assertFalse(list.isLoadingMore)
        assertEquals(1, list.rows.size)
    }

    @Test
    fun aFailedFirstPageShowsTheErrorAndRetryReloads() = runTest {
        feed.nearbyResults[NARROW to null] = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(FeedPhase.ERROR, vm.state.value.nearby.phase)

        fullNearby(fart("a"))
        vm.onAction(FeedAction.Retry)
        advanceUntilIdle()

        assertEquals(FeedPhase.CONTENT, vm.state.value.nearby.phase)
    }

    @Test
    fun aFailedRefreshKeepsWhatWasThere() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()
        feed.nearbyResults[NARROW to null] = AppResult.Failure(AppError.NetworkUnavailable)

        vm.onAction(FeedAction.Refresh)
        advanceUntilIdle()

        val list = vm.state.value.nearby
        assertEquals(FeedPhase.CONTENT, list.phase)
        assertEquals(1, list.rows.size)
        assertFalse(list.isRefreshing)
    }

    @Test
    fun returningAfterFiveMinutesRefreshesButNotBefore() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()

        now += FeedState.STALE_AFTER_MS - 1
        vm.onAction(FeedAction.Shown)
        advanceUntilIdle()
        assertEquals(1, feed.nearbyRequests.size)

        now += 1
        vm.onAction(FeedAction.Shown)
        advanceUntilIdle()
        assertEquals(2, feed.nearbyRequests.size)
    }

    @Test
    fun blockedAuthorsAreHiddenButOwnFartsStay() = runTest {
        fullNearby(fart("a"), fart("mine", author = ME))
        val vm = viewModel()
        advanceUntilIdle()

        safety.emitBlocked("gary", ME)
        advanceUntilIdle()

        assertEquals(listOf("mine"), vm.state.value.visibleRows(FeedSegment.NEARBY).map { it.fart.id })
    }

    @Test
    fun authorNamesAreReadOnceAndBlankNamesAreUnknown() = runTest {
        fullNearby(fart("a"), fart("b"), fart("t", author = "toot"), fart("mine", author = ME))
        val vm = viewModel()
        advanceUntilIdle()

        val names = vm.state.value.names
        assertEquals(AuthorName.Known("Gassy Gary"), names["gary"])
        assertEquals(AuthorName.Unknown, names["toot"])
        assertFalse(ME in names, "no read for your own name")
    }

    @Test
    fun aRowOpensTheSheetAndViewOnMapHandsAFeedLink() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        val events = events(vm)
        advanceUntilIdle()

        vm.onAction(FeedAction.RowTapped("a"))
        assertEquals("a", vm.state.value.selectedFart?.id)
        assertTrue(tracked.contains(AnalyticsEvent.MarkerOpened(isOwn = false, AnalyticsEvent.MarkerSource.FEED)))

        vm.onAction(FeedAction.ViewOnMap("a"))
        assertEquals(FeedEvent.OpenOnMap(FartLink("a", DeepLinkOrigin.Feed)), events.last())
    }

    @Test
    fun authorTapsOpenOthersProfilesButNotYourOwn() = runTest {
        val vm = viewModel()
        val events = events(vm)
        advanceUntilIdle()

        vm.onAction(FeedAction.AuthorTapped(ME))
        vm.onAction(FeedAction.AuthorTapped("gary"))

        assertEquals(listOf<FeedEvent>(FeedEvent.OpenUser("gary")), events)
    }

    @Test
    fun deletingYourFartFromTheSheetDropsItsRow() = runTest {
        fullNearby(fart("mine", author = ME))
        val vm = viewModel()
        val events = events(vm)
        advanceUntilIdle()

        vm.onAction(FeedAction.RowTapped("mine"))
        vm.onAction(FeedAction.RequestDeleteFromDetail)
        vm.onAction(FeedAction.ConfirmDelete)

        assertEquals(FeedEvent.DeleteFart("mine"), events.last())
        assertEquals(FeedPhase.EMPTY, vm.state.value.nearby.phase)
        assertNull(vm.state.value.selectedFart)
    }

    @Test
    fun emptyStateActionsBecomeEvents() = runTest {
        val vm = viewModel()
        val events = events(vm)
        advanceUntilIdle()

        vm.onAction(FeedAction.LogFirstTapped)
        vm.onAction(FeedAction.OpenMapTapped)
        vm.onAction(FeedAction.FindPeopleTapped)

        assertEquals(listOf(FeedEvent.OpenLog, FeedEvent.OpenMap, FeedEvent.FindPeople), events)
    }

    @Test
    fun signingOutClearsEverything() = runTest {
        fullNearby(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()

        sessions.set(SessionState.SignedOut)
        advanceUntilIdle()

        assertEquals(FeedState(), vm.state.value)
    }

    @Test
    fun loadMoreWorksAgainOnceBackOnline() = runTest {
        network.online = false
        fullNearby(fart("a"))
        feed.nearbyResults[NARROW to CURSOR] = page(fart("b"))
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.state.value.isOffline)

        network.online = true
        vm.onAction(FeedAction.LoadMore)
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), vm.state.value.nearby.rows.map { it.fart.id })
        assertFalse(vm.state.value.isOffline)
    }

    @Test
    fun theFooterRetryAfterAFailedRefreshOfTheLastPageRefreshes() = runTest {
        fullNearby(fart("a"), next = null)
        feed.nearbyResults[WIDE to null] = page(fart("a"))
        val vm = viewModel()
        advanceUntilIdle()
        val reads = feed.nearbyRequests.size
        feed.nearbyResults[NARROW to null] = AppResult.Failure(AppError.NetworkUnavailable)
        vm.onAction(FeedAction.Refresh)
        advanceUntilIdle()
        assertTrue(vm.state.value.nearby.pageFailed)

        fullNearby(fart("a"), fart("b"))
        vm.onAction(FeedAction.LoadMore)
        advanceUntilIdle()

        assertTrue(feed.nearbyRequests.size > reads + 1, "the retry read the first page again")
        assertFalse(vm.state.value.nearby.pageFailed)
        assertEquals(2, vm.state.value.nearby.rows.size)
    }

    @Test
    fun followingRowsGetADistanceToo() = runTest {
        follow(1)
        location.status = LocationPermission.GRANTED
        location.lastKnown = DeviceLocation(41.01, 28.98)
        feed.followingResults[null] = page(fart("f", visibility = VisibilityMode.FOLLOWERS))
        farts.fetchResults["f"] = FartFetch.Found(fart("f"), isHidden = false, isRemoved = false)

        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(DistanceBucket.UnderOneKm, vm.state.value.following.rows.single().distance)
    }

    @Test
    fun blockedAuthorsAreFilteredFromTheFirstPageAndTheirNamesNeverRead() = runTest {
        safety.startBlocked("gary")
        fullNearby(fart("a"), fart("t", author = "toot"))

        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(listOf("t"), vm.state.value.visibleRows(FeedSegment.NEARBY).map { it.fart.id })
        assertFalse("gary" in vm.state.value.names)
    }

    private companion object {
        const val ME = "me"
        const val NOW = 1_764_000_000_000L
        const val NARROW = 9
        const val WIDE = 21
        val PUBLIC = VisibilityMode.PUBLIC
        val CURSOR = OwnFartsCursor(1, "x")
    }
}

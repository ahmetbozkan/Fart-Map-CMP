package com.ahmetbozkan.fartmap.feature.profile

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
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
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.StreakHint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.time.Instant

/** The my-profile screen's stats, history and Collection behaviour (`16-my-profile/screens/my-profile.md`). */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileStatsHistoryTest {
    private val user = SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(user)
    private val profiles = FakeProfileRepository()
    private val stats = FakeUserStatsRepository()
    private val ownFarts = FakeOwnFartsRepository()
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val bean = CosmeticItem("avatar_free_bean", CosmeticType.AVATAR, "Bean Bandit", true, true, 10)
    private val king = CosmeticItem("avatar_king", CosmeticType.AVATAR, "The Gas King", false, true, 30)
    private val cosmetics = FakeCosmeticRepository(catalog = listOf(bean, king), owned = emptySet())
    private val today = LocalDate(2026, 12, 15)
    private val clock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-12-15T12:00:00Z")
    }

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(): ProfileViewModel {
        profiles.publicProfiles.value = mapOf("u1" to PublicProfile("Zesty Tuba 12", "avatar_free_bean"))
        return ProfileViewModel(
            sessions = sessions,
            profiles = profiles,
            stats = stats,
            cosmetics = cosmetics,
            ownFarts = ownFarts,
            analytics = AnalyticsTracker { tracked += it },
            network = network,
            follows = FakeFollowRepository(),
            clock = clock,
            zone = TimeZone.UTC,
        )
    }

    private fun TestScope.recording(vm: ProfileViewModel): List<ProfileEvent> {
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    private fun fart(id: String, ts: Long) =
        MapFart(
            id = id,
            authorUid = "u1",
            lat = 0.0,
            lng = 0.0,
            flavorLevel = 3,
            timestampEpochMs = ts,
            visibility = VisibilityMode.PUBLIC
        )

    private fun page(vararg ids: String, next: OwnFartsCursor? = null) =
        OwnFartsPage(ids.mapIndexed { i, id -> fart(id, 1_000L - i) }, next)

    private fun streak(current: Int, best: Int, last: LocalDate?) = UserStats(
        fartsLogged = 10,
        reactionsReceived = 4,
        daysActive = 3,
        currentStreak = current,
        bestStreak = best,
        lastStreakDay = last,
        countries = listOf("FR", "TR"),
        countryCount = 2,
    )

    // ---- Stats and streak hint (decisions 4–6) ----

    @Test
    fun theStatsShowTheServerNumbersAndCountries() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(streak(current = 3, best = 5, last = today)))

        val shown = vm.state.value.stats!!
        assertEquals(3, shown.streak)
        assertEquals(5, shown.best)
        assertEquals(StreakHint.NONE, shown.hint)
        assertEquals(10, shown.farts)
        assertEquals(4, shown.reactions)
        assertEquals(2, shown.countryCount)
        assertEquals(listOf("FR", "TR"), shown.countries)
    }

    @Test
    fun theHintIsNewBeforeTheFirstLog() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(streak(current = 0, best = 0, last = null)))
        assertEquals(StreakHint.NEW, vm.state.value.stats?.hint)
    }

    @Test
    fun theHintSaysTodayIsOpenWhenTheLastLogWasYesterday() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(streak(current = 4, best = 4, last = LocalDate(2026, 12, 14))))
        assertEquals(4, vm.state.value.stats?.streak)
        assertEquals(StreakHint.TODAY_OPEN, vm.state.value.stats?.hint)
    }

    @Test
    fun aMissedDayShowsZeroAndKeepsTheBest() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(streak(current = 6, best = 9, last = LocalDate(2026, 12, 12))))
        assertEquals(0, vm.state.value.stats?.streak)
        assertEquals(9, vm.state.value.stats?.best)
        assertEquals(StreakHint.LAPSED, vm.state.value.stats?.hint)
    }

    @Test
    fun retryResubscribesAfterAStatsFailure() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Failed)
        assertTrue(vm.state.value.statsFailed)

        vm.onAction(ProfileAction.RetryStats)
        assertEquals(2, stats.subscriptions.size)
        assertFalse(vm.state.value.statsFailed)
        stats.emit(UserStatsUpdate.Loaded(streak(current = 1, best = 1, last = today)))
        assertEquals(1, vm.state.value.stats?.streak)
    }

    @Test
    fun theCountriesSheetOpensOnlyWithCountries() = runTest {
        val vm = viewModel()
        vm.onAction(ProfileAction.OpenCountries)
        assertFalse(vm.state.value.countrySheetOpen) // no stats yet

        stats.emit(UserStatsUpdate.Loaded(streak(current = 1, best = 1, last = today)))
        vm.onAction(ProfileAction.OpenCountries)
        assertTrue(vm.state.value.countrySheetOpen)
        vm.onAction(ProfileAction.DismissCountries)
        assertFalse(vm.state.value.countrySheetOpen)
    }

    // ---- History (decisions 1, 7, 8, 10, 11) ----

    @Test
    fun theFirstPageShowsAndLoadMoreAppendsUntilTheEnd() = runTest {
        val vm = viewModel()
        assertTrue(vm.state.value.history.loading)

        val cursor = OwnFartsCursor(999, "b")
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a", "b", next = cursor), isFromCache = false))
        assertEquals(listOf("a", "b"), vm.state.value.history.rows.map { it.id })
        assertFalse(vm.state.value.history.endReached)

        ownFarts.pages[cursor] = AppResult.Success(page("c", next = null))
        vm.onAction(ProfileAction.LoadMore)
        assertEquals(listOf("a", "b", "c"), vm.state.value.history.rows.map { it.id })
        assertTrue(vm.state.value.history.endReached)

        vm.onAction(ProfileAction.LoadMore) // nothing older
        assertEquals(listOf(cursor), ownFarts.requested)
    }

    @Test
    fun aFailedPageShowsRetryAndRetryLoadsIt() = runTest {
        val vm = viewModel()
        val cursor = OwnFartsCursor(999, "a")
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a", next = cursor), isFromCache = false))
        ownFarts.pages[cursor] = AppResult.Failure(AppError.NetworkUnavailable)

        vm.onAction(ProfileAction.LoadMore)
        assertTrue(vm.state.value.history.pageFailed)
        vm.onAction(ProfileAction.LoadMore) // blocked until Retry
        assertEquals(1, ownFarts.requested.size)

        ownFarts.pages[cursor] = AppResult.Success(page("b"))
        vm.onAction(ProfileAction.RetryPage)
        assertFalse(vm.state.value.history.pageFailed)
        assertEquals(listOf("a", "b"), vm.state.value.history.rows.map { it.id })
    }

    @Test
    fun aLiveUpdateOfTheSameFirstPageKeepsTheOlderPages() = runTest {
        val vm = viewModel()
        val cursor = OwnFartsCursor(999, "b")
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a", "b", next = cursor), isFromCache = false))
        ownFarts.pages[cursor] = AppResult.Success(page("c", next = null))
        vm.onAction(ProfileAction.LoadMore)

        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a", "b", next = cursor), isFromCache = false)) // a reaction
        assertEquals(listOf("a", "b", "c"), vm.state.value.history.rows.map { it.id })
    }

    @Test
    fun aNewLogDropsTheOlderPagesSoNoRowGoesMissing() = runTest {
        val vm = viewModel()
        val cursor = OwnFartsCursor(999, "b")
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a", "b", next = cursor), isFromCache = false))
        ownFarts.pages[cursor] = AppResult.Success(page("c", "d", next = OwnFartsCursor(1, "d")))
        vm.onAction(ProfileAction.LoadMore)

        // A new log pushes "b" out of the first page: keeping "c, d" would skip "b".
        val shifted = OwnFartsCursor(998, "a")
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("new", "a", next = shifted), isFromCache = false))
        assertEquals(listOf("new", "a"), vm.state.value.history.rows.map { it.id })

        ownFarts.pages[shifted] = AppResult.Success(page("b", "c", "d"))
        vm.onAction(ProfileAction.LoadMore)
        assertEquals(listOf("new", "a", "b", "c", "d"), vm.state.value.history.rows.map { it.id })
    }

    @Test
    fun aVisitResubscribesALiveListThatEndedAndRederivesTheStreak() = runTest {
        val vm = viewModel()
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a"), isFromCache = false))
        ownFarts.recent.emit(OwnFartsUpdate.Failed(AppError.Unknown))
        assertEquals(listOf("a"), vm.state.value.history.rows.map { it.id }) // the stale page stays

        val subscribed = ownFarts.observed.size
        vm.onAction(ProfileAction.Refresh)
        assertEquals(subscribed + 1, ownFarts.observed.size)
    }

    @Test
    fun aFailedFirstPageCanBeRetried() = runTest {
        val vm = viewModel()
        ownFarts.recent.emit(OwnFartsUpdate.Failed(AppError.Unknown))
        assertTrue(vm.state.value.history.firstFailed)

        vm.onAction(ProfileAction.RetryHistory) // re-subscribes (the fake replays the failure first)
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a"), isFromCache = false))
        assertEquals(listOf("a"), vm.state.value.history.rows.map { it.id })
        assertFalse(vm.state.value.history.firstFailed)
    }

    @Test
    fun refreshDropsTheOlderPages() = runTest {
        val vm = viewModel()
        val cursor = OwnFartsCursor(999, "a")
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a", next = cursor), isFromCache = false))
        ownFarts.pages[cursor] = AppResult.Success(page("b"))
        vm.onAction(ProfileAction.LoadMore)

        vm.onAction(ProfileAction.Refresh)
        assertEquals(listOf("a"), vm.state.value.history.rows.map { it.id })
        assertFalse(vm.state.value.history.endReached)
    }

    @Test
    fun cachedHistoryWithoutNetworkIsOffline() = runTest {
        val vm = viewModel()
        network.online = false
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a"), isFromCache = true))
        assertTrue(vm.state.value.offline)

        network.online = true
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a"), isFromCache = false))
        assertFalse(vm.state.value.offline)
    }

    @Test
    fun aRowTapOpensTheFartAndTheEmptyCtaOpensTheLogSheet() = runTest {
        val vm = viewModel()
        val events = recording(vm)

        vm.onAction(ProfileAction.FartTapped("f9"))
        vm.onAction(ProfileAction.LogFirst)

        assertEquals(listOf(ProfileEvent.OpenFart("f9"), ProfileEvent.OpenLog), events)
        assertTrue(tracked.none { it is AnalyticsEvent.MarkerOpened }) // the map tracks the open
    }

    // ---- Collection (decision 15) ----

    @Test
    fun theCollectionShowsOwnedAndLockedAndALockedTapOpensTheUnlockSheet() = runTest {
        val vm = viewModel()
        val events = recording(vm)

        val collection = vm.state.value.collection!!
        assertEquals(listOf("avatar_free_bean", "avatar_king"), collection.tiles.map { it.id })
        assertEquals(1, collection.remaining)

        vm.onAction(ProfileAction.CollectionLocked("avatar_free_bean")) // owned: nothing to unlock
        vm.onAction(ProfileAction.CollectionLocked("avatar_king"))
        vm.onAction(ProfileAction.CollectionShown)

        assertEquals(listOf<ProfileEvent>(ProfileEvent.OpenUnlock(UnlockTarget.Item("avatar_king"))), events)
        assertEquals(
            listOf(
                AnalyticsEvent.CollectionTapped(AnalyticsEvent.CollectionTarget.LOCKED_ITEM),
                AnalyticsEvent.CollectionViewed,
            ),
            tracked,
        )
    }

    @Test
    fun theCollectionImpressionCountsOncePerVisit() = runTest {
        val vm = viewModel()
        vm.onAction(ProfileAction.CollectionShown)
        vm.onAction(ProfileAction.CollectionShown) // scrolled away and back

        vm.onAction(ProfileAction.Refresh) // left the tab and came back
        vm.onAction(ProfileAction.CollectionShown)

        assertEquals(2, tracked.count { it == AnalyticsEvent.CollectionViewed })
    }

    @Test
    fun signingOutClearsEverything() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(streak(current = 1, best = 1, last = today)))
        ownFarts.recent.emit(OwnFartsUpdate.Loaded(page("a"), isFromCache = false))

        sessions.set(SessionState.SignedOut)
        assertNull(vm.state.value.stats)
        assertNull(vm.state.value.collection)
        assertTrue(vm.state.value.history.rows.isEmpty())
    }
}

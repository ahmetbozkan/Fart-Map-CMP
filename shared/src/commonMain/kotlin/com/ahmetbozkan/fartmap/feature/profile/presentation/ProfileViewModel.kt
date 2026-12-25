package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.collectionPreview
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.nullUntilFirst
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/**
 * The Profile tab (`16-my-profile/screens/my-profile.md`). The header joins the public profile and the avatar's
 * catalog name; the stats are the server-kept `user_stats` (ADR-0027), with the streak read through
 * [UserStats.displayStreak] on the device's local date. The Collection card shows owned and locked avatars from the
 * catalog and the owned set (UX only; the server decides). "My farts" is the live first page of the user's own farts
 * followed by older pages loaded on demand ([OwnFartsRepository]); a tap hands the fart to the Map tab.
 *
 * Edit profile opens the edit sheet ([EditProfileViewModel]); the server's one-time name-reset notice shows here.
 * Linking is offered only to guests.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions", "LongParameterList") // one screen's actions; its sources
class ProfileViewModel(
    private val sessions: SessionRepository,
    private val profiles: ProfileRepository,
    private val stats: UserStatsRepository,
    private val cosmetics: CosmeticRepository,
    private val ownFarts: OwnFartsRepository,
    private val analytics: AnalyticsTracker,
    private val network: NetworkStatus,
    private val follows: FollowRepository,
    private val clock: Clock = Clock.System,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<ProfileState, ProfileAction, ProfileEvent>(ProfileState()) {

    // The Active uid shown. Set in `flatMapLatest` and read by actions; both run on the main dispatcher.
    private var uid: String? = null
    private val statsAttempt = MutableStateFlow(0)
    private val historyAttempt = MutableStateFlow(0)

    // History: the live first page and the older pages loaded after it.
    private var head: List<MapFart> = emptyList()
    private var headNext: OwnFartsCursor? = null
    private var headLoaded = false
    private var older: List<MapFart> = emptyList()
    private var olderNext: OwnFartsCursor? = null
    private var olderLoaded = false
    private var pageJob: Job? = null

    /** `collection_viewed` fires once per visit to the tab (a revisit or a new user resets it), not per scroll. */
    private var collectionViewed = false

    /** The live first-page listener ended after it had loaded (the stale head stays; a visit re-subscribes). */
    private var headListenerEnded = false

    /** The last server stats, so a visit can re-derive the streak after midnight without a new snapshot. */
    private var lastStats: UserStats? = null

    private var entitlements = Entitlements()

    init {
        viewModelScope.launch {
            sessions.session.collect { session ->
                val guest = session is SessionState.Active && session.kind == SessionState.Kind.ANONYMOUS
                setState { copy(canLink = guest) }
            }
        }
        val uids = sessions.session.map { (it as? SessionState.Active)?.uid }.distinctUntilChanged()
        viewModelScope.launch {
            uids.flatMapLatest { uid ->
                this@ProfileViewModel.uid = uid
                if (uid == null) flowOf(null) else snapshots(uid)
            }.collect(::show)
        }
        viewModelScope.launch {
            uids.flatMapLatest { uid -> if (uid == null) flowOf(false) else profiles.observeNameResetNotice(uid) }
                .collect { notice -> setState { copy(nameResetNotice = notice) } }
        }
        viewModelScope.launch {
            uids.flatMapLatest { uid ->
                val none = flowOf(Entitlements())
                if (uid == null) none else cosmetics.observeEntitlements(uid).onStart { emit(Entitlements()) }
            }.collect { entitlements = it }
        }
        viewModelScope.launch {
            uids.flatMapLatest { uid -> if (uid == null) flowOf(null) else statsOf(uid) }.collect(::showStats)
        }
        viewModelScope.launch {
            uids.flatMapLatest { uid -> if (uid == null) flowOf(null) else follows.observeCounts(uid) }
                .collect { counts -> setState { copy(counts = counts) } }
        }
        viewModelScope.launch {
            uids.flatMapLatest { uid ->
                resetHistory()
                if (uid == null) {
                    flowOf(null)
                } else {
                    historyAttempt.flatMapLatest { ownFarts.observeRecent(uid, PAGE_SIZE) }
                }
            }.collect(::showHead)
        }
    }

    /** One wrapper so "no profile doc" (null inside) differs from "not heard yet" (null wrapper). */
    private data class ProfileRead(val profile: PublicProfile?)

    /** Null fields: not arrived yet. */
    private data class Snapshot(
        val profile: ProfileRead?,
        val catalog: List<CosmeticItem>?,
        val owned: Set<String>?,
    )

    private fun snapshots(uid: String): Flow<Snapshot> = combine(
        profiles.observePublicProfile(uid).map(::ProfileRead).nullUntilFirst(),
        cosmetics.observeCatalog().nullUntilFirst(),
        cosmetics.observeOwnedItemIds(uid).nullUntilFirst(),
        ::Snapshot,
    )

    /** Null: not arrived yet (or retrying). The retry counter re-subscribes after a failure ended the listener. */
    private fun statsOf(uid: String): Flow<UserStatsUpdate?> =
        statsAttempt.flatMapLatest { stats.observeOwnStats(uid).nullUntilFirst() }

    private fun show(snapshot: Snapshot?) {
        if (snapshot == null) {
            setState {
                copy(
                    header = ProfileHeaderState(),
                    collection = null,
                )
            }
            return
        }
        val catalog = snapshot.catalog
        val owned = snapshot.owned
        val profile = snapshot.profile?.profile
        val avatarId = profile?.avatarId
        val header = ProfileHeaderState(
            loaded = snapshot.profile != null,
            displayName = profile?.displayName,
            avatarId = avatarId,
            avatarName = avatarId?.let { avatarName(it, catalog.orEmpty()) },
            isSupporter = profile?.isSupporter == true,
        )
        val collection = if (catalog != null && owned != null) collectionPreview(catalog, owned, avatarId) else null
        setState { copy(header = header, collection = collection) }
    }

    /**
     * Only while all-access really runs: the badge can outlive it by a moment, and the page would then be an offer, which
     * opens from the Store and the unlock sheet only (store decision 4).
     */
    private fun openAllAccess() {
        if (entitlements.hasAllAccess(clock.now().toEpochMilliseconds())) sendEvent(ProfileEvent.OpenAllAccess)
    }

    private fun showStats(update: UserStatsUpdate?) {
        when (update) {
            null -> {
                lastStats = null
                setState { copy(stats = null, statsFailed = false) }
            }
            UserStatsUpdate.Failed -> {
                lastStats = null
                setState { copy(stats = null, statsFailed = true) }
            }
            is UserStatsUpdate.Loaded -> {
                lastStats = update.stats
                setState { copy(stats = profileStats(update.stats), statsFailed = false) }
            }
        }
    }

    private fun profileStats(stats: UserStats): ProfileStats {
        val today = clock.todayIn(zone)
        val streak = stats.displayStreak(today).coerceAtLeast(0)
        val best = stats.bestStreak.coerceAtLeast(streak)
        val hint = when {
            stats.lastStreakDay == null -> StreakHint.NEW
            streak == 0 && best > 0 -> StreakHint.LAPSED
            stats.lastStreakDay == today.minus(DatePeriod(days = 1)) -> StreakHint.TODAY_OPEN
            else -> StreakHint.NONE
        }
        return ProfileStats(
            streak = streak,
            best = best,
            hint = hint,
            farts = stats.fartsLogged.coerceAtLeast(0),
            reactions = stats.reactionsReceived.coerceAtLeast(0),
            countryCount = stats.countryCount.coerceAtLeast(stats.countries.size),
            countries = stats.countries,
        )
    }

    private fun avatarName(id: String, catalog: List<CosmeticItem>): String? =
        (catalog.firstOrNull { it.id == id } ?: StarterCosmetics.items.firstOrNull { it.id == id })?.name

    // ---- History ----

    private fun resetHistory() {
        collectionViewed = false
        headListenerEnded = false
        pageJob?.cancel()
        head = emptyList()
        headNext = null
        headLoaded = false
        older = emptyList()
        olderNext = null
        olderLoaded = false
        setState { copy(history = HistoryState(), offline = false) }
    }

    private fun showHead(update: OwnFartsUpdate?) {
        when (update) {
            null -> return
            is OwnFartsUpdate.Failed -> {
                if (headLoaded) {
                    headListenerEnded = true
                } else {
                    setState { copy(history = history.copy(loading = false, firstFailed = true)) }
                }
            }
            is OwnFartsUpdate.Loaded -> {
                // The first page shifted (a new log pushed its last row down): the older pages no longer join it
                // without a gap, so drop them and page on from the new first page.
                if (headLoaded && update.page.next != headNext) dropOlder()
                head = update.page.farts
                headNext = update.page.next
                headLoaded = true
                headListenerEnded = false
                setState { copy(offline = update.isFromCache && !network.isOnline()) }
                publishHistory(pageLoading = pageJob?.isActive == true, pageFailed = state.value.history.pageFailed)
            }
        }
    }

    /** The cursor of the next older page: after the older pages if any were loaded, else after the first page. */
    private fun nextCursor(): OwnFartsCursor? = if (olderLoaded) olderNext else headNext

    private fun publishHistory(pageLoading: Boolean = false, pageFailed: Boolean = false) {
        val headIds = head.mapTo(HashSet()) { it.id }
        setState {
            copy(
                history = HistoryState(
                    rows = head + older.filter { it.id !in headIds },
                    loading = false,
                    firstFailed = false,
                    pageLoading = pageLoading,
                    pageFailed = pageFailed,
                    endReached = headLoaded && nextCursor() == null,
                    nowEpochMs = clock.now().toEpochMilliseconds(),
                ),
            )
        }
    }

    private fun loadMore() {
        val history = state.value.history
        val uid = uid
        val cursor = nextCursor()
        if (uid == null || !headLoaded || cursor == null) return
        if (history.pageLoading || history.pageFailed || pageJob?.isActive == true) return
        publishHistory(pageLoading = true)
        pageJob = viewModelScope.launch {
            when (val result = ownFarts.pageAfter(uid, cursor, PAGE_SIZE)) {
                is AppResult.Success -> {
                    older = older + result.value.farts
                    olderNext = result.value.next
                    olderLoaded = true
                    publishHistory()
                }
                is AppResult.Failure -> publishHistory(pageFailed = true)
            }
        }
    }

    /** A visit to the tab (decision 8): fresh older pages, today's streak, and a retry of whatever had failed. */
    private fun refresh() {
        collectionViewed = false
        dropOlder()
        if (headLoaded) publishHistory()
        lastStats?.let { stats -> setState { copy(stats = profileStats(stats)) } }
        if (state.value.statsFailed) statsAttempt.value++
        if (state.value.history.firstFailed) {
            retryHistory()
        } else if (headListenerEnded) {
            headListenerEnded = false
            historyAttempt.value++
        }
    }

    private fun dropOlder() {
        pageJob?.cancel()
        older = emptyList()
        olderNext = null
        olderLoaded = false
    }

    private fun retryHistory() {
        setState { copy(history = history.copy(loading = true, firstFailed = false)) }
        historyAttempt.value++
    }

    // ---- Actions ----

    override fun onAction(action: ProfileAction) {
        when (action) {
            ProfileAction.LinkGoogle -> linkGoogle()
            ProfileAction.OpenAllAccess -> openAllAccess()
            ProfileAction.OpenSettings -> sendEvent(ProfileEvent.OpenSettings)
            is ProfileAction.OpenLists -> if (uid != null) sendEvent(ProfileEvent.OpenLists(action.tab))
            ProfileAction.EditProfile -> if (state.value.canEdit) sendEvent(ProfileEvent.OpenEditProfile)
            ProfileAction.DismissNameNotice -> dismissNameNotice()
            is ProfileAction.AvatarUnlocked -> wear(action.avatarId)
            ProfileAction.OpenCountries, ProfileAction.DismissCountries, ProfileAction.CollectionStore,
            is ProfileAction.CollectionLocked, ProfileAction.CollectionShown -> onCardAction(action)
            else -> onListAction(action)
        }
    }

    /** Stats retry and "My farts": paging, retries, refresh, taps. */
    private fun onListAction(action: ProfileAction) {
        when (action) {
            ProfileAction.RetryStats -> if (state.value.statsFailed) statsAttempt.value++
            ProfileAction.LoadMore -> loadMore()
            ProfileAction.RetryPage -> retryPage()
            ProfileAction.RetryHistory -> if (state.value.history.firstFailed) retryHistory()
            ProfileAction.Refresh -> refresh()
            is ProfileAction.FartTapped -> sendEvent(ProfileEvent.OpenFart(action.fartId))
            ProfileAction.LogFirst -> sendEvent(ProfileEvent.OpenLog)
            else -> Unit
        }
    }

    /** The Countries card and sheet, and the Collection card. */
    private fun onCardAction(action: ProfileAction) {
        when (action) {
            ProfileAction.OpenCountries -> openCountries()
            ProfileAction.DismissCountries -> setState { copy(countrySheetOpen = false) }
            ProfileAction.CollectionStore -> {
                analytics.track(AnalyticsEvent.CollectionTapped(AnalyticsEvent.CollectionTarget.STORE))
                sendEvent(ProfileEvent.OpenStore)
            }
            is ProfileAction.CollectionLocked -> onCollectionLocked(action.avatarId)
            ProfileAction.CollectionShown -> if (!collectionViewed) {
                collectionViewed = true
                analytics.track(AnalyticsEvent.CollectionViewed)
            }
            else -> Unit
        }
    }

    private fun retryPage() {
        if (!state.value.history.pageFailed) return
        publishHistory()
        loadMore()
    }

    private fun openCountries() {
        if ((state.value.stats?.countryCount ?: 0) > 0) setState { copy(countrySheetOpen = true) }
    }

    private fun onCollectionLocked(avatarId: String) {
        val tile = state.value.collection?.tiles?.firstOrNull { it.id == avatarId } ?: return
        if (!tile.locked) return
        analytics.track(AnalyticsEvent.CollectionTapped(AnalyticsEvent.CollectionTarget.LOCKED_ITEM))
        sendEvent(ProfileEvent.OpenUnlock(UnlockTarget.Item(avatarId)))
    }

    private fun wear(avatarId: String) {
        val uid = uid
        if (uid == null || !state.value.canEdit) return
        val result = profiles.updateAvatar(uid, avatarId)
        if (result is AppResult.Failure) sendEvent(ProfileEvent.ShowMessage(result.error))
    }

    private fun dismissNameNotice() {
        val uid = uid ?: return
        setState { copy(nameResetNotice = false) }
        val result = profiles.clearNameResetNotice(uid)
        if (result is AppResult.Failure) sendEvent(ProfileEvent.ShowMessage(result.error))
    }

    private fun linkGoogle() {
        if (state.value.linking || !state.value.canLink) return
        setState { copy(linking = true) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(linking = false) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) sendEvent(ProfileEvent.Linked)
                is AppResult.Failure -> sendEvent(failureEvent(result.error))
            }
        }
    }

    private fun failureEvent(error: AppError): ProfileEvent =
        if (error == AppError.Conflict) ProfileEvent.LinkConflict else ProfileEvent.ShowMessage(error)

    private companion object {
        /** Farts per page of "My farts" (decision 1). */
        const val PAGE_SIZE = 20
    }
}

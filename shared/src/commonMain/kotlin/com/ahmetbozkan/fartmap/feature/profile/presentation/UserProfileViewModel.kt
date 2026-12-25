package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.fart.AuthorFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.follow.FollowGate
import com.ahmetbozkan.fartmap.core.domain.follow.FollowOutcome
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowState
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStats
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.nullUntilFirst
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * Someone else's profile (`18-other-profiles/screens/someone-profile.md`). [targetUid] is never the viewer's own uid
 * (the shell sends that to the Profile tab). Everything the server decides stays the server's:
 * - the Follow button comes from the rules-gated `follow_gates` doc ([FollowRepository.followGate]) and the viewer's
 *   live follow state; a gate that couldn't be read hides the button (fail closed);
 * - "Their farts" lists only what the rules let the viewer read: PUBLIC, plus FOLLOWERS while following. A gate of
 *   NONE skips the query; a refused query shows the same neutral "nothing public" line, so the page never says why;
 * - follows are online-only writes, awaited and bounded; report, block and unblock are handed off (work offline).
 *
 * [source] is only for `profile_viewed`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions", "LongParameterList") // one screen's actions; its sources
class UserProfileViewModel(
    private val targetUid: String,
    source: AnalyticsEvent.ProfileSource,
    trackView: Boolean,
    private val sessions: SessionRepository,
    private val profiles: ProfileRepository,
    private val follows: FollowRepository,
    private val publicStats: PublicStatsRepository,
    private val authorFarts: AuthorFartsRepository,
    private val safety: SafetyRepository,
    private val cosmetics: CosmeticRepository,
    private val analytics: AnalyticsTracker,
    private val network: NetworkStatus,
    private val logger: Logger,
    private val clock: Clock = Clock.System,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<UserProfileState, UserProfileAction, UserProfileEvent>(
    UserProfileState(streakSeed = targetUid.hashCode()),
) {
    private val viewer: SessionState.Active? get() = sessions.session.value as? SessionState.Active

    private val profileAttempt = MutableStateFlow(0)
    private val statsAttempt = MutableStateFlow(0)

    // What the page is built from; each null until it arrives.
    private var profile: ProfileRead? = null
    private var profileTimedOut = false
    private var blocked: Boolean? = null
    private var gate: GateRead? = null
    private var followState: FollowState? = null
    private var catalog: List<CosmeticItem> = emptyList()
    private var owned: Set<String> = emptySet()
    private var viewerAvatarId: String? = null
    private var lastStats: PublicStats? = null

    // "Their farts": pages loaded so far, with the query they were loaded with.
    private var rows: List<MapFart> = emptyList()
    private var next: OwnFartsCursor? = null
    private var loadedWithFollowers: Boolean? = null
    private var fartsJob: Job? = null

    /** One wrapper so "no profile doc" (null inside) differs from "not heard yet" (null wrapper). */
    private data class ProfileRead(val profile: PublicProfile?)

    /** The gate as read: [gate] is null when it couldn't be read at all. */
    private data class GateRead(val gate: FollowGate?)

    init {
        // Back from one of their farts pushes the profile again: that's the same visit, not a new view.
        if (trackView) analytics.track(AnalyticsEvent.ProfileViewed(source))
        setState { copy(offline = !network.isOnline()) }
        viewModelScope.launch {
            profileAttempt.flatMapLatest { profiles.observePublicProfile(targetUid).map(::ProfileRead) }
                .collect { read ->
                    profile = read
                    publish()
                }
        }
        viewModelScope.launch { watchProfileTimeout() }
        viewModelScope.launch {
            viewerUids().flatMapLatest { uid -> if (uid == null) emptyFlow() else safety.observeBlockedUids(uid) }
                .map { targetUid in it }
                .distinctUntilChanged()
                .collect { isBlocked ->
                    val unblocked = blocked == true && !isBlocked
                    blocked = isBlocked
                    // After an unblock the gate is read again (it was NONE while blocked) and the farts reload. The
                    // profile shows meanwhile, without Follow, so a slow read never leaves the blocked card up.
                    if (unblocked) {
                        gate = null
                        setState { copy(farts = HistoryState(loading = true), nothingPublic = false) }
                        publish()
                        readGate()
                    } else {
                        publish()
                        loadFartsIfReady()
                    }
                }
        }
        viewModelScope.launch {
            viewerUids().flatMapLatest { uid ->
                if (uid == null) emptyFlow() else follows.observeFollowState(uid, targetUid)
            }.collect { state ->
                followState = state
                publish()
                loadFartsIfReady()
            }
        }
        viewModelScope.launch {
            follows.observeCounts(targetUid).collect { counts -> setState { copy(counts = counts) } }
        }
        viewModelScope.launch {
            statsAttempt.flatMapLatest { publicStats.observePublicStats(targetUid).nullUntilFirst() }
                .collect(::showStats)
        }
        viewModelScope.launch { watchCosmetics() }
        viewModelScope.launch { readGate() }
    }

    private fun viewerUids(): Flow<String?> =
        sessions.session.map { (it as? SessionState.Active)?.uid }.distinctUntilChanged()

    /** The catalog, the viewer's owned set and the viewer's worn avatar: only for "Get this look". */
    private suspend fun watchCosmetics() {
        viewerUids().flatMapLatest { uid ->
            if (uid == null) {
                emptyFlow()
            } else {
                combine(
                    cosmetics.observeCatalog().onStart { emit(emptyList()) },
                    cosmetics.observeOwnedItemIds(uid).onStart { emit(emptySet()) },
                    profiles.observePublicProfile(uid).onStart { emit(null) },
                ) { items, ownedIds, own -> Triple(items, ownedIds, own?.avatarId) }
            }
        }.collect { (items, ownedIds, avatar) ->
            catalog = items
            owned = ownedIds
            viewerAvatarId = avatar
        }
    }

    /** No profile snapshot within [PROFILE_TIMEOUT] (offline with nothing cached, or stuck): the page fails. */
    private suspend fun watchProfileTimeout() {
        profileAttempt.collect {
            profileTimedOut = false
            delay(PROFILE_TIMEOUT)
            if (profile == null || blocked == null) {
                profileTimedOut = true
                publish()
            }
        }
    }

    private suspend fun readGate() {
        gate = when (val result = follows.followGate(targetUid)) {
            is AppResult.Success -> GateRead(result.value)
            is AppResult.Failure -> {
                // Fail closed: no button. Retry and Refresh read it again.
                logger.warn(feature = FEATURE, operation = "follow_gate", event = "gate_read_failed", error = result.error)
                GateRead(null)
            }
        }
        publish()
        loadFartsIfReady(force = true)
    }

    // ---- What the page shows ----

    private fun publish() {
        val read = profile
        val shown = read?.profile
        val page = when {
            blocked == true -> UserProfilePage.BLOCKED
            // Until the block list is known too: a profile someone blocked never flashes before its blocked card.
            read == null || blocked == null ->
                if (profileTimedOut) UserProfilePage.FAILED else UserProfilePage.LOADING
            // A missing doc offline may just be an empty cache: offer Retry instead of "left the building".
            shown == null -> if (network.isOnline()) UserProfilePage.NOT_AVAILABLE else UserProfilePage.FAILED
            else -> UserProfilePage.READY
        }
        val avatarId = shown?.avatarId
        val header = ProfileHeaderState(
            loaded = read != null,
            displayName = shown?.displayName,
            avatarId = avatarId,
            avatarName = avatarId?.let { item(it)?.name },
            isSupporter = shown?.isSupporter == true,
        )
        setState {
            copy(
                page = page,
                header = header,
                // Unblocked elsewhere: nothing left to ask.
                safety = if (safety == UserSafetyStep.UNBLOCK_CONFIRM && page != UserProfilePage.BLOCKED) {
                    UserSafetyStep.NONE
                } else {
                    safety
                },
                button = button(),
                // A gate of NONE (an adult on a teen, a block) means the rules would refuse the list too.
                followingOpen = shown?.followingListPublic == true &&
                    gate?.gate.let { it == FollowGate.OPEN || it == FollowGate.REQUEST },
            )
        }
    }

    private fun button(): FollowButton {
        val read = gate ?: return FollowButton.HIDDEN
        return when (read.gate) {
            null, FollowGate.NONE -> FollowButton.HIDDEN
            FollowGate.OPEN, FollowGate.REQUEST -> when (followState) {
                FollowState.FOLLOWING -> FollowButton.FOLLOWING
                FollowState.REQUESTED -> FollowButton.REQUESTED
                FollowState.NONE -> if (read.gate == FollowGate.OPEN) FollowButton.FOLLOW else FollowButton.REQUEST
                null -> FollowButton.HIDDEN
            }
        }
    }

    private fun showStats(update: PublicStatsUpdate?) {
        when (update) {
            null -> setState { copy(stats = null, statsFailed = false) }
            PublicStatsUpdate.Failed -> {
                lastStats = null
                setState { copy(stats = null, statsFailed = true) }
            }
            is PublicStatsUpdate.Loaded -> {
                lastStats = update.stats
                setState { copy(stats = profileStats(update.stats), statsFailed = false) }
            }
        }
    }

    /** The public numbers as the stat blocks show them; the streak hint is the calm one for others (decision 6). */
    private fun profileStats(stats: PublicStats): ProfileStats {
        val streak = stats.displayStreak(clock.todayIn(zone)).coerceAtLeast(0)
        val best = stats.bestStreak.coerceAtLeast(streak)
        val hint = when {
            best == 0 -> StreakHint.OTHER_NEW
            streak == 0 -> StreakHint.OTHER_LAPSED
            else -> StreakHint.NONE
        }
        return ProfileStats(
            streak = streak,
            best = best,
            hint = hint,
            farts = stats.fartsLogged.coerceAtLeast(0),
            reactions = 0,
            countryCount = stats.countryCount.coerceAtLeast(0),
            countries = emptyList(),
        )
    }

    // ---- Their farts ----

    /**
     * Loads the first page once the gate and the follow state are known, and again when following changes which
     * farts the viewer may read. [force]: reload even if the query is unchanged (a fresh gate).
     */
    private fun loadFartsIfReady(force: Boolean = false) {
        val read = gate
        val withFollowers = followState?.let { it == FollowState.FOLLOWING }
        when {
            read == null || blocked == null -> Unit
            // A gate of NONE never queries the list (decision 4).
            read.gate == FollowGate.NONE || blocked == true -> showNothingPublic()
            withFollowers == null -> Unit
            // A failed first page waits for Retry or Refresh; only a changed query reloads on its own.
            force || loadedWithFollowers != withFollowers -> loadFirst(withFollowers)
        }
    }

    private fun showNothingPublic() {
        fartsJob?.cancel()
        rows = emptyList()
        next = null
        loadedWithFollowers = null
        setState { copy(nothingPublic = true, farts = HistoryState(loading = false, endReached = true)) }
    }

    private fun state() = state.value

    private fun loadFirst(withFollowers: Boolean) {
        fartsJob?.cancel()
        loadedWithFollowers = withFollowers
        rows = emptyList()
        next = null
        setState { copy(farts = HistoryState(loading = true), nothingPublic = false) }
        fartsJob = viewModelScope.launch {
            when (val result = authorFarts.page(targetUid, withFollowers, after = null, limit = PAGE_SIZE)) {
                is AppResult.Success -> {
                    rows = result.value.farts
                    next = result.value.next
                    publishFarts()
                }
                is AppResult.Failure -> if (result.error == AppError.PermissionDenied) {
                    // The rules refused the list (a block or a band rule landed since the gate read): say nothing.
                    showNothingPublic()
                } else {
                    setState { copy(farts = HistoryState(loading = false, firstFailed = true)) }
                }
            }
        }
    }

    private fun publishFarts(pageLoading: Boolean = false, pageFailed: Boolean = false) {
        setState {
            copy(
                farts = HistoryState(
                    rows = rows,
                    loading = false,
                    pageLoading = pageLoading,
                    pageFailed = pageFailed,
                    endReached = next == null,
                    nowEpochMs = clock.now().toEpochMilliseconds(),
                ),
            )
        }
    }

    private fun loadMore() {
        val cursor = next ?: return
        val withFollowers = loadedWithFollowers
        if (withFollowers == null || state().farts.isBusy || fartsJob?.isActive == true) return
        publishFarts(pageLoading = true)
        fartsJob = viewModelScope.launch {
            when (val result = authorFarts.page(targetUid, withFollowers, after = cursor, limit = PAGE_SIZE)) {
                is AppResult.Success -> {
                    val seen = rows.mapTo(HashSet()) { it.id }
                    rows = rows + result.value.farts.filter { it.id !in seen }
                    next = result.value.next
                    publishFarts()
                }
                is AppResult.Failure -> publishFarts(pageFailed = true)
            }
        }
    }

    // ---- Actions ----

    override fun onAction(action: UserProfileAction) {
        when (action) {
            UserProfileAction.Back -> sendEvent(UserProfileEvent.Close)
            UserProfileAction.OpenFollowing -> if (state().followingOpen) sendEvent(UserProfileEvent.OpenFollowing)
            UserProfileAction.Retry -> retry()
            UserProfileAction.Refresh -> refresh()
            UserProfileAction.FollowTapped -> followTapped()
            UserProfileAction.ConfirmFollowChange -> confirmFollowChange()
            UserProfileAction.DismissConfirm -> setState { copy(confirm = null) }
            is UserProfileAction.FartTapped -> sendEvent(UserProfileEvent.OpenFart(action.fartId))
            UserProfileAction.AvatarTapped, UserProfileAction.WearLook, UserProfileAction.LookInStore,
            UserProfileAction.DismissLook -> onLookAction(action)
            UserProfileAction.OpenReport, is UserProfileAction.PickReason, UserProfileAction.SubmitReport,
            UserProfileAction.OpenBlock, UserProfileAction.BlockAfterReport, UserProfileAction.ConfirmBlock,
            UserProfileAction.DismissSafety, UserProfileAction.OpenUnblock,
            UserProfileAction.ConfirmUnblock -> onSafetyAction(action)
            else -> onListAction(action)
        }
    }

    private fun onListAction(action: UserProfileAction) {
        when (action) {
            UserProfileAction.RetryStats -> if (state().statsFailed) statsAttempt.value++
            UserProfileAction.LoadMore -> loadMore()
            UserProfileAction.RetryPage -> if (state().farts.pageFailed) {
                publishFarts()
                loadMore()
            }
            UserProfileAction.RetryFarts -> if (state().farts.firstFailed) loadFartsIfReady(force = true)
            else -> Unit
        }
    }

    /** Retry on the failed page: everything that hasn't answered is asked again. */
    private fun retry() {
        setState { copy(offline = !network.isOnline()) }
        if (state().page != UserProfilePage.FAILED) return
        profile = null
        profileTimedOut = false
        publish()
        profileAttempt.value++
        if (gate?.gate == null) viewModelScope.launch { readGate() }
        if (state().statsFailed) statsAttempt.value++
    }

    /** Back from the Map: today's streak, and a retry of whatever had failed. */
    private fun refresh() {
        setState { copy(offline = !network.isOnline()) }
        lastStats?.let { stats -> setState { copy(stats = profileStats(stats)) } }
        if (state().statsFailed) statsAttempt.value++
        if (gate?.gate == null) viewModelScope.launch { readGate() }
        if (state().farts.firstFailed) loadFartsIfReady(force = true)
    }

    private fun followTapped() {
        if (state().followBusy) return
        when (state().button) {
            FollowButton.FOLLOW, FollowButton.REQUEST -> follow()
            FollowButton.FOLLOWING -> setState { copy(confirm = FollowConfirm.UNFOLLOW) }
            FollowButton.REQUESTED -> setState { copy(confirm = FollowConfirm.CANCEL_REQUEST) }
            FollowButton.HIDDEN -> Unit
        }
    }

    private fun follow() {
        val active = viewer ?: return
        if (!network.isOnline()) {
            sendEvent(UserProfileEvent.FollowFailed(AppError.NetworkUnavailable, canRetry = false))
            return
        }
        setState { copy(followBusy = true) }
        viewModelScope.launch {
            val result = follows.follow(active.uid, targetUid, active.ageBand)
            setState { copy(followBusy = false) }
            when (result) {
                is AppResult.Success -> analytics.track(
                    AnalyticsEvent.FollowCreated(
                        if (result.value == FollowOutcome.FOLLOWING) {
                            AnalyticsEvent.FollowPath.OPEN
                        } else {
                            AnalyticsEvent.FollowPath.REQUEST
                        },
                    ),
                )
                is AppResult.Failure -> followFailed(result.error)
            }
        }
    }

    private fun confirmFollowChange() {
        val confirm = state().confirm
        val active = viewer
        setState { copy(confirm = null) }
        when {
            confirm == null || active == null -> Unit
            !network.isOnline() -> followFailed(AppError.NetworkUnavailable)
            else -> unfollow(active.uid, confirm)
        }
    }

    /** Unfollows, or cancels the pending request ([confirm] says which, for analytics). */
    private fun unfollow(uid: String, confirm: FollowConfirm) {
        setState { copy(followBusy = true) }
        viewModelScope.launch {
            val result = follows.unfollow(uid, targetUid)
            setState { copy(followBusy = false) }
            when (result) {
                is AppResult.Success -> analytics.track(
                    if (confirm == FollowConfirm.UNFOLLOW) {
                        AnalyticsEvent.Unfollowed
                    } else {
                        AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.CANCELLED)
                    },
                )
                is AppResult.Failure -> followFailed(result.error)
            }
        }
    }

    /** A refusal may mean the gate changed (a block, a band rule): read it again so the button follows the server. */
    private fun followFailed(error: AppError) {
        sendEvent(UserProfileEvent.FollowFailed(error, canRetry = error != AppError.NetworkUnavailable))
        if (error == AppError.PermissionDenied) viewModelScope.launch { readGate() }
    }

    // ---- Report, block, unblock (decisions 8 and 9) ----

    private fun onSafetyAction(action: UserProfileAction) {
        when (action) {
            // Someone blocked can still be reported (blocked-people decision 9).
            UserProfileAction.OpenReport -> if (state().page in reportablePages) {
                setState { copy(safety = UserSafetyStep.REPORT_PICK, reportReason = null) }
            }
            is UserProfileAction.PickReason -> if (state().safety == UserSafetyStep.REPORT_PICK) {
                setState { copy(reportReason = action.reason) }
            }
            UserProfileAction.SubmitReport -> submitReport()
            UserProfileAction.OpenBlock -> if (state().page == UserProfilePage.READY) {
                setState { copy(safety = UserSafetyStep.BLOCK_CONFIRM) }
            }
            UserProfileAction.BlockAfterReport -> if (state().canBlockAfterReport) {
                setState { copy(safety = UserSafetyStep.BLOCK_CONFIRM) }
            }
            UserProfileAction.ConfirmBlock -> confirmBlock()
            UserProfileAction.DismissSafety -> setState { copy(safety = UserSafetyStep.NONE, reportReason = null) }
            else -> onUnblockAction(action)
        }
    }

    private fun onUnblockAction(action: UserProfileAction) {
        when (action) {
            UserProfileAction.OpenUnblock -> if (state().page == UserProfilePage.BLOCKED) {
                setState { copy(safety = UserSafetyStep.UNBLOCK_CONFIRM) }
            }
            UserProfileAction.ConfirmUnblock -> unblock()
            else -> Unit
        }
    }

    private fun submitReport() {
        val uid = viewer?.uid ?: return
        val reason = state().reportReason
        if (state().safety != UserSafetyStep.REPORT_PICK || reason == null) return
        when (val result = safety.reportUser(uid, targetUid, reason)) {
            is AppResult.Success -> {
                setState { copy(safety = UserSafetyStep.REPORT_SENT) }
                analytics.track(AnalyticsEvent.ReportSubmitted(AnalyticsEvent.SafetyTarget.USER, reason))
            }
            is AppResult.Failure -> {
                setState { copy(safety = UserSafetyStep.NONE, reportReason = null) }
                sendEvent(UserProfileEvent.ShowMessage(result.error))
            }
        }
    }

    /** The page turns into the blocked card through the block listener (the write is applied locally at once). */
    private fun confirmBlock() {
        val uid = viewer?.uid ?: return
        if (state().safety != UserSafetyStep.BLOCK_CONFIRM) return
        setState { copy(safety = UserSafetyStep.NONE, reportReason = null, confirm = null, look = null) }
        when (val result = safety.blockUser(uid, targetUid)) {
            is AppResult.Success -> analytics.track(AnalyticsEvent.BlockApplied(AnalyticsEvent.SafetyTarget.USER))
            is AppResult.Failure -> sendEvent(UserProfileEvent.ShowMessage(result.error))
        }
    }

    /** Nothing is restored (ADR-0034): the profile comes back with a fresh gate. */
    private fun unblock() {
        val uid = viewer?.uid ?: return
        if (state().safety != UserSafetyStep.UNBLOCK_CONFIRM) return
        setState { copy(safety = UserSafetyStep.NONE) }
        when (val result = safety.unblockUser(uid, targetUid)) {
            is AppResult.Success -> sendEvent(UserProfileEvent.Unblocked)
            is AppResult.Failure -> sendEvent(UserProfileEvent.ShowMessage(result.error))
        }
    }

    // ---- Get this look (decision 11) ----

    private fun onLookAction(action: UserProfileAction) {
        when (action) {
            UserProfileAction.AvatarTapped -> openLook()
            UserProfileAction.WearLook -> wearLook()
            UserProfileAction.LookInStore -> {
                val look = state().look ?: return
                if (look.status != CosmeticStatus.LOCKED) return
                analytics.track(AnalyticsEvent.LookTapped(AnalyticsEvent.LookTarget.STORE))
                setState { copy(look = null) }
                sendEvent(UserProfileEvent.OpenStore(look.avatarId))
            }
            UserProfileAction.DismissLook -> setState { copy(look = null) }
            else -> Unit
        }
    }

    private fun item(id: String): CosmeticItem? =
        catalog.firstOrNull { it.id == id } ?: StarterCosmetics.items.firstOrNull { it.id == id }

    /** Only for an avatar the viewer could have: owned, free, or on sale. A retired, unowned one opens nothing. */
    private fun openLook() {
        val avatar = state().header.avatarId?.takeIf { state().page == UserProfilePage.READY }?.let(::item)
        val look = avatar?.let { item ->
            cosmeticStatus(item, owned)?.let { LookSheet(item.id, item.name, it, wearing = item.id == viewerAvatarId) }
        } ?: return
        setState { copy(look = look) }
        analytics.track(AnalyticsEvent.LookViewed)
    }

    private fun wearLook() {
        val look = state().look?.takeIf { it.status != CosmeticStatus.LOCKED && !it.wearing }
        val uid = viewer?.uid
        if (look == null || uid == null) return
        analytics.track(AnalyticsEvent.LookTapped(AnalyticsEvent.LookTarget.WEAR))
        setState { copy(look = null) }
        when (val result = profiles.updateAvatar(uid, look.avatarId)) {
            is AppResult.Success -> sendEvent(UserProfileEvent.LookWorn)
            is AppResult.Failure -> sendEvent(UserProfileEvent.ShowMessage(result.error))
        }
    }

    /** A request in flight, or a failed page waiting for Retry: no new page now. */
    private val HistoryState.isBusy: Boolean get() = loading || pageLoading || pageFailed

    companion object {
        /** Farts per page of "Their farts" (decision 7). */
        const val PAGE_SIZE = 20

        private const val FEATURE = "user_profile"

        /** How long the page waits for a first profile snapshot before offering Retry. */
        val PROFILE_TIMEOUT = 10.seconds

        private val reportablePages = setOf(UserProfilePage.READY, UserProfilePage.BLOCKED)
    }
}

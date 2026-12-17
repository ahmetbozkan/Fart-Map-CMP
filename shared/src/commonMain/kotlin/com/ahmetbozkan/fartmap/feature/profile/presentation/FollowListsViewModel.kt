package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.follow.FOLLOW_LIST_LIMIT
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRequest
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * Followers / Following (`18-other-profiles/screens/follow-lists.md`). [theirUid] null = the viewer's own two tabs,
 * opened on [tab]; otherwise [theirUid]'s opted-in Following list, which the rules only let through when they turned
 * "Show who I follow" on, there's no block, and a teen's list only to teens (decision 7).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions", "LongParameterList") // one screen's actions; its sources
class FollowListsViewModel(
    private val theirUid: String?,
    tab: FollowTab,
    private val sessions: SessionRepository,
    private val profiles: ProfileRepository,
    private val follows: FollowRepository,
    private val analytics: AnalyticsTracker,
    private val network: NetworkStatus,
) : StateViewModel<FollowListsState, FollowListsAction, FollowListsEvent>(
    FollowListsState(
        mine = theirUid == null,
        tab = if (theirUid == null) tab else FollowTab.FOLLOWING,
        seed = theirUid.hashCode(),
    ),
) {
    private val viewer: SessionState.Active? get() = sessions.session.value as? SessionState.Active
    private val attempt = MutableStateFlow(0)

    // What the page is built from; each list null until its first snapshot.
    private var followerRows: List<PersonRow>? = null
    private var followingRows: List<PersonRow>? = null
    private var requestRows: List<PersonRow> = emptyList()
    private var followerCount: Int? = null
    private var timedOut = false
    private val busy = mutableSetOf<String>()

    init {
        setState { copy(offline = !network.isOnline()) }
        viewModelScope.launch { watchTimeout() }
        if (theirUid == null) observeMine() else observeTheirs(theirUid)
    }

    private fun viewerSessions(): Flow<SessionState.Active?> =
        sessions.session.map { it as? SessionState.Active }.distinctUntilChanged { a, b -> a?.uid == b?.uid }

    /** Per [attempt] (Retry), the active viewer's lists; nothing while signed out. */
    private fun <T> perViewer(block: (SessionState.Active) -> Flow<T>): Flow<T> =
        attempt.flatMapLatest { viewerSessions() }
            .flatMapLatest { active -> active?.let(block) ?: emptyFlow() }

    private fun observeMine() {
        viewModelScope.launch {
            perViewer { me ->
                rowsOf(follows.observeFollowers(me.uid, me.ageBand).map { uids -> uids - me.uid })
            }.collect { rows ->
                followerRows = rows
                publish()
            }
        }
        viewModelScope.launch {
            perViewer { me ->
                val sent = follows.observeSentRequests(me.uid).onStart { emit(emptyList()) }
                combine(follows.observeFollowing(me.uid), sent) { following, requested ->
                    // Requests I sent come first (decision 6); a person is never listed twice.
                    requested.filter { it !in following }.map { it to true } + following.map { it to false }
                }.flatMapLatest { pairs ->
                    rowsOf(flowOf(pairs.map { it.first }.filter { it != me.uid })).map { rows ->
                        val asked = pairs.filter { it.second }.map { it.first }.toSet()
                        rows.map { it.copy(requested = it.uid in asked) }
                    }
                }
            }.collect { rows ->
                followingRows = rows
                publish()
            }
        }
        viewModelScope.launch {
            perViewer { me ->
                rowsOf(
                    follows.observeRequests(me.uid, me.ageBand).map { it.map(FollowRequest::fromUid) }
                )
            }
                .collect { rows ->
                    requestRows = rows
                    publish()
                }
        }
        viewModelScope.launch {
            perViewer { me -> follows.observeCounts(me.uid) }.collect { counts ->
                followerCount = counts.followers
                setState { copy(followerCount = counts.followers, followingCount = counts.following) }
                publish()
            }
        }
        viewModelScope.launch {
            perViewer { me -> profiles.observePublicProfile(me.uid) }.collect { own ->
                setState { copy(ownerName = own?.displayName, showWhoIFollow = own?.followingListPublic == true) }
            }
        }
    }

    private fun observeTheirs(uid: String) {
        viewModelScope.launch {
            perViewer { me -> rowsOf(follows.observeFollowing(uid).map { uids -> uids - me.uid }) }.collect { rows ->
                followingRows = rows
                publish()
            }
        }
        viewModelScope.launch {
            profiles.observePublicProfile(uid).collect { their -> setState { copy(ownerName = their?.displayName) } }
        }
    }

    /** Each uid with its public name and avatar, live; a row shows a placeholder until its profile arrives. */
    private fun rowsOf(
        uids: Flow<List<String>>
    ): Flow<List<PersonRow>> = uids.distinctUntilChanged().flatMapLatest { ids ->
        if (ids.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                ids.distinct().map { uid ->
                    profiles.observePublicProfile(uid).onStart { emit(null) }
                        .map { PersonRow(uid, it?.displayName, it?.avatarId) }
                },
            ) { it.toList() }
        }
    }

    /** No first snapshot within [LIST_TIMEOUT] (offline with nothing cached, or a refused read): the list fails. */
    private suspend fun watchTimeout() {
        attempt.collectLatest {
            delay(LIST_TIMEOUT)
            timedOut = true
            publish()
        }
    }

    private fun publish() {
        val adult = viewer?.ageBand != AgeBand.TEEN
        val listed = followerRows
        // Only once both have arrived, and never from a capped list (the difference would count adults too).
        val complete = listed?.takeIf { adult && it.size < FOLLOW_LIST_LIMIT }
        val fans = followerCount?.let { count -> complete?.let { (count - it.size).coerceAtLeast(0) } } ?: 0
        setState {
            copy(
                followers = list(followerRows),
                following = list(followingRows),
                requests = requestRows.map(::withBusy),
                youngFans = fans,
                viewerTeen = !adult,
            )
        }
    }

    private fun list(rows: List<PersonRow>?): PeopleList = when {
        rows != null -> PeopleList(loading = false, rows = rows.map(::withBusy))
        timedOut -> PeopleList(loading = false, failed = true)
        else -> PeopleList()
    }

    private fun withBusy(row: PersonRow) = if (row.uid in busy) row.copy(busy = true) else row

    override fun onAction(action: FollowListsAction) {
        when (action) {
            FollowListsAction.Back -> sendEvent(FollowListsEvent.Close)
            FollowListsAction.Refresh -> setState { copy(offline = !network.isOnline()) }
            FollowListsAction.Retry -> retry()
            is FollowListsAction.SelectTab -> if (state.value.mine) setState { copy(tab = action.tab) }
            is FollowListsAction.OpenPerson -> openPerson(action.uid)
            is FollowListsAction.SetShowWhoIFollow -> setShowWhoIFollow(action.on)
            else -> onChangeAction(action)
        }
    }

    /** The actions that change the follow graph: confirm sheets, requests. */
    private fun onChangeAction(action: FollowListsAction) {
        when (action) {
            is FollowListsAction.RemoveTapped -> confirm(action.uid, followerRows, ListConfirm::Remove)
            is FollowListsAction.FollowingTapped -> confirm(action.uid, followingRows) { uid, name ->
                val requested = followingRows?.firstOrNull { it.uid == uid }?.requested == true
                if (requested) ListConfirm.CancelRequest(uid, name) else ListConfirm.Unfollow(uid, name)
            }
            FollowListsAction.ConfirmChange -> confirmChange()
            FollowListsAction.DismissConfirm -> setState { copy(confirm = null) }
            is FollowListsAction.Approve -> answer(action.uid, approve = true)
            is FollowListsAction.Decline -> answer(action.uid, approve = false)
            else -> Unit
        }
    }

    private fun openPerson(uid: String) {
        if (uid != viewer?.uid) sendEvent(FollowListsEvent.OpenProfile(uid))
    }

    private fun retry() {
        followerRows = null
        followingRows = null
        requestRows = emptyList()
        timedOut = false
        setState { copy(offline = !network.isOnline()) }
        attempt.value += 1
        publish()
    }

    private fun confirm(uid: String, rows: List<PersonRow>?, make: (String, String) -> ListConfirm) {
        if (!state.value.mine || uid in busy) return
        val row = rows?.firstOrNull { it.uid == uid } ?: return
        setState { copy(confirm = make(uid, row.displayName.orEmpty())) }
    }

    private fun confirmChange() {
        val confirm = state.value.confirm
        val me = viewer
        setState { copy(confirm = null) }
        when {
            confirm == null || me == null -> Unit
            !network.isOnline() -> sendEvent(FollowListsEvent.NeedsConnection)
            else -> write(confirm.uid, retry = reopen(confirm)) {
                when (confirm) {
                    is ListConfirm.Remove -> follows.removeFollower(me.uid, confirm.uid)
                        .also { if (it is AppResult.Success) analytics.track(AnalyticsEvent.FollowerRemoved) }
                    is ListConfirm.Unfollow -> follows.unfollow(me.uid, confirm.uid)
                        .also { if (it is AppResult.Success) analytics.track(AnalyticsEvent.Unfollowed) }
                    is ListConfirm.CancelRequest -> follows.unfollow(me.uid, confirm.uid).also {
                        if (it is AppResult.Success) {
                            analytics.track(
                                AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.CANCELLED)
                            )
                        }
                    }
                }
            }
        }
    }

    /** Retry after a failed change asks again, so a stale tap never writes without the sheet. */
    private fun reopen(confirm: ListConfirm): FollowListsAction = when (confirm) {
        is ListConfirm.Remove -> FollowListsAction.RemoveTapped(confirm.uid)
        is ListConfirm.Unfollow, is ListConfirm.CancelRequest -> FollowListsAction.FollowingTapped(confirm.uid)
    }

    /** Approve or decline a teen's request (decision 4): decline is silent and has no confirm. */
    private fun answer(uid: String, approve: Boolean) {
        val me = viewer
        when {
            me == null || !state.value.mine || uid in busy -> Unit
            !network.isOnline() -> sendEvent(FollowListsEvent.NeedsConnection)
            else -> writeAnswer(me.uid, uid, approve)
        }
    }

    private fun writeAnswer(myUid: String, uid: String, approve: Boolean) {
        val retry = if (approve) FollowListsAction.Approve(uid) else FollowListsAction.Decline(uid)
        write(uid, retry) {
            val result = if (approve) follows.approveRequest(myUid, uid) else follows.declineRequest(myUid, uid)
            if (result is AppResult.Success) {
                val outcome = if (approve) {
                    AnalyticsEvent.FollowRequestResult.APPROVED
                } else {
                    AnalyticsEvent.FollowRequestResult.DECLINED
                }
                analytics.track(AnalyticsEvent.FollowRequestResolved(outcome))
            }
            result
        }
    }

    /** One row's write: the row shows busy until the server answers; the listeners then drop or move it. */
    private fun write(uid: String, retry: FollowListsAction, run: suspend () -> AppResult<Unit>) {
        busy += uid
        publish()
        viewModelScope.launch {
            val result = run()
            busy -= uid
            publish()
            if (result is AppResult.Failure) sendEvent(FollowListsEvent.ActionFailed(result.error, retry))
        }
    }

    /** ADR-0012's switch: a local write that the server applies later, so it works offline too. */
    private fun setShowWhoIFollow(on: Boolean) {
        val me = viewer ?: return
        if (!state.value.mine || state.value.showWhoIFollow == on) return
        when (val result = profiles.setFollowingListPublic(me.uid, on)) {
            is AppResult.Success -> {
                setState { copy(showWhoIFollow = on) }
                analytics.track(AnalyticsEvent.FollowingListVisibilityChanged(on))
            }
            is AppResult.Failure -> sendEvent(
                FollowListsEvent.ActionFailed(result.error, FollowListsAction.SetShowWhoIFollow(on))
            )
        }
    }

    companion object {
        /** How long a list waits for its first snapshot before offering Retry. */
        val LIST_TIMEOUT = 10.seconds
    }
}

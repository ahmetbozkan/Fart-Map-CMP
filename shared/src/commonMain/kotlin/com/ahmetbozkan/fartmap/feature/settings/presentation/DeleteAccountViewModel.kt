package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.Storefront
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Asks, then runs [DeleteAccount]. Success ends the session, so the root leaves this page and no event is sent. A
 * failure while still signed in offers to finish: the server's deletion is safe to repeat, also when it had already
 * finished and only the answer got lost. If the profile was gone by then, the root shows this page again in place of
 * the age gate, with a new ViewModel, so [DeletionProgress] says where it stands.
 */
@OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // one dependency per collaborator
class DeleteAccountViewModel(
    private val sessions: SessionRepository,
    private val deleteAccount: DeleteAccount,
    progress: DeletionProgress,
    private val cosmetics: CosmeticRepository,
    private val storefront: Storefront,
    private val network: NetworkStatus,
    private val logger: Logger,
    private val clock: Clock,
) : StateViewModel<DeleteAccountState, DeleteAccountAction, DeleteAccountEvent>(
    DeleteAccountState(isUnfinished = progress.isStarted),
) {
    private var entitlements: Entitlements? = null
    private var reconnectJob: Job? = null

    init {
        viewModelScope.launch {
            sessions.session
                .mapNotNull { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .flatMapLatest(cosmetics::observeEntitlements)
                .collect {
                    entitlements = it
                    checkAllAccess()
                }
        }
        checkConnection()
    }

    override fun onAction(action: DeleteAccountAction) {
        if (state.value.isDeleting) return
        when (action) {
            DeleteAccountAction.Resumed -> {
                checkConnection()
                checkAllAccess()
            }
            DeleteAccountAction.DeleteTapped -> if (canDelete()) setState { copy(isAsking = true) }
            DeleteAccountAction.Confirm -> confirm()
            DeleteAccountAction.Cancel -> setState { copy(isAsking = false) }
            DeleteAccountAction.OpenSubscriptions ->
                sendEvent(DeleteAccountEvent.OpenUrl(storefront.subscriptionsUrl))
            DeleteAccountAction.PageNotOpened -> onPageNotOpened()
            DeleteAccountAction.Back -> sendEvent(DeleteAccountEvent.Close)
        }
    }

    /** Without a profile counts too: the account itself still has to go. */
    private fun isSignedIn() = sessions.session.value.let { it is SessionState.Active || it is SessionState.NeedsAgeBand }

    /** Known to be offline: nothing is started, so nothing can break off halfway. */
    private fun canDelete(): Boolean {
        checkConnection()
        return isSignedIn() && !state.value.isOffline
    }

    private fun confirm() {
        if (!state.value.isAsking) return
        setState { copy(isAsking = false) }
        if (!canDelete()) return
        setState { copy(isDeleting = true, isUnfinished = false) }
        viewModelScope.launch {
            val result = deleteAccount()
            if (result is AppResult.Failure && isSignedIn()) {
                setState { copy(isDeleting = false, isUnfinished = true) }
                checkConnection()
            }
        }
    }

    private fun checkAllAccess() {
        val isActive = entitlements?.hasAllAccess(clock.now().toEpochMilliseconds()) == true
        setState { copy(hasAllAccess = isActive) }
    }

    private fun checkConnection() {
        val offline = !network.isOnline()
        setState { copy(isOffline = offline) }
        if (!offline || reconnectJob?.isActive == true) return
        // [NetworkStatus] can only be asked, so the page asks every now and then, and only while it's offline.
        reconnectJob = viewModelScope.launch {
            while (!network.isOnline()) delay(RECONNECT_CHECK)
            setState { copy(isOffline = false) }
        }
    }

    private fun onPageNotOpened() {
        logger.warn(
            feature = "settings",
            operation = "open_subscriptions",
            event = "page_not_opened",
            error = AppError.Unknown,
        )
        sendEvent(DeleteAccountEvent.ShowPageFailed)
    }

    companion object {
        val RECONNECT_CHECK = 3.seconds
    }
}

package com.ahmetbozkan.fartmap.core.data.purchases

import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.PurchasesClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Keeps the purchase SDK on the signed-in user (guests included, ADR-0016) from app start: a payment that finished
 * outside the app (cash, a killed process) is only acknowledged while the SDK runs, and Google refunds it after three
 * days otherwise. A failure is logged and not retried here: every store call checks the user again.
 */
class PurchasesSessionSync(
    private val session: SessionRepository,
    private val purchases: PurchasesClient,
    private val logger: Logger,
) {
    fun start(scope: CoroutineScope): Job = session.session
        .filterNot { it is SessionState.Loading }
        .map { (it as? SessionState.Active)?.uid }
        .distinctUntilChanged()
        .onEach { uid ->
            val result = if (uid == null) purchases.signOut() else purchases.signIn(uid)
            if (result is AppResult.Failure) {
                logger.warn(
                    feature = "purchases",
                    operation = if (uid == null) "sign_out" else "sign_in",
                    event = "purchases_session_sync_failed",
                    error = result.error,
                )
            }
        }
        .launchIn(scope)
}

package com.ahmetbozkan.fartmap.firebase.firestore

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen
import kotlin.coroutines.cancellation.CancellationException

private const val INITIAL_RETRY_MS = 1_000L
private const val MAX_RETRY_MS = 30_000L
private const val MAX_RETRY_SHIFT = 5L

/** Listener backoff: 1 s, doubling, capped at 30 s. */
internal fun listenRetryDelay(attempt: Long): Long =
    (INITIAL_RETRY_MS shl attempt.coerceAtMost(MAX_RETRY_SHIFT).toInt()).coerceAtMost(MAX_RETRY_MS)

/**
 * A listener that never gives up: each failure is reported through [onFailure] (which logs it) and the flow is
 * collected again after [retryDelayMs]. A cancellation is never retried.
 */
internal fun <T> Flow<T>.retryListening(
    onFailure: (Throwable) -> Unit,
    retryDelayMs: (attempt: Long) -> Long = ::listenRetryDelay,
): Flow<T> = retryWhen { failure, attempt ->
    if (failure is CancellationException) return@retryWhen false
    onFailure(failure)
    delay(retryDelayMs(attempt))
    true
}

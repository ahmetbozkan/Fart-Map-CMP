package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The latest opened link, held in memory until the main shell takes it (STORY-01-08-04). Platform shells offer raw
 * input; only validated links are kept. Koin single; no persistence (the notification is the durable copy), and it
 * survives sign-out so a link tapped while signed out opens after sign-in (eligibility is re-checked then).
 */
class DeepLinkInbox(private val logger: Logger) {
    private val _pending = MutableStateFlow<FartLink?>(null)
    val pending: StateFlow<FartLink?> = _pending.asStateFlow()

    fun offerUrl(url: String?) = offer(DeepLinkParser.parseUrl(url), url)

    fun offerPush(link: String?, type: String?) = offer(DeepLinkParser.parsePush(link, type), link)

    /** Clears only if [link] is still the pending one (a newer link survives). */
    fun consume(link: FartLink) {
        _pending.compareAndSet(link, null)
    }

    // Never logs the raw input or the id: only a reason category.
    private fun offer(parsed: FartLink?, raw: String?) {
        if (parsed != null) {
            _pending.value = parsed
        } else {
            logger.warn(
                feature = FEATURE,
                operation = "offer",
                event = "deep_link_rejected",
                error = AppError.ValidationFailed(FEATURE),
                attributes = mapOf("reason" to DeepLinkParser.rejectReason(raw)),
            )
        }
    }

    private companion object {
        const val FEATURE = "deep_link"
    }
}
